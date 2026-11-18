package vn.stagepass.core.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Mọi lỗi trả về cùng một dạng: { "error": mã, "message": câu tiếng Việt, "fields": {...} }. */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    public record ErrorBody(String error, String message, Map<String, String> fields) {}

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorBody> api(ApiException e) {
        return ResponseEntity.status(e.status()).body(new ErrorBody(e.code(), e.getMessage(), null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> invalid(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ErrorBody("invalid", "Thông tin chưa hợp lệ", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestPartException.class})
    ResponseEntity<ErrorBody> unreadable(Exception e) {
        return ResponseEntity.badRequest().body(new ErrorBody("invalid", "Dữ liệu gửi lên không đúng", null));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> tooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ErrorBody("too_large", "Tệp quá lớn, video tối đa 300 MB", null));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorBody> conflict(DataIntegrityViolationException e) {
        // 23505 = trùng khóa duy nhất; các lỗi ràng buộc khác (quá dài, sai kiểu...) là lỗi dữ liệu gửi lên.
        String state = sqlState(e);
        if ("23505".equals(state)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorBody("conflict", "Dữ liệu bị trùng, hãy thử lại", null));
        }
        log.warn("Vi phạm ràng buộc dữ liệu (SQLState {})", state, e);
        return ResponseEntity.badRequest().body(new ErrorBody("invalid", "Thông tin chưa hợp lệ", null));
    }

    private static String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql && sql.getSQLState() != null) return sql.getSQLState();
        }
        return null;
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorBody> noRoute(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorBody("not_found", "Không tìm thấy", null));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorBody> badParam(MethodArgumentTypeMismatchException e) {
        // vd. id không phải UUID, số trang không phải số
        return ResponseEntity.badRequest().body(new ErrorBody("invalid", "Tham số không hợp lệ", null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception e) {
        // Lỗi chuẩn của Spring MVC (sai phương thức 405, sai Content-Type 415, thiếu tham số 400...) đã mang sẵn mã HTTP.
        if (e instanceof ErrorResponse er && er.getStatusCode().is4xxClientError()) {
            int code = er.getStatusCode().value();
            String msg = code == 405 ? "Phương thức không được hỗ trợ" : code == 415 ? "Định dạng dữ liệu không được hỗ trợ" : "Yêu cầu không hợp lệ";
            return ResponseEntity.status(code).body(new ErrorBody(code == 405 ? "method_not_allowed" : "invalid", msg, null));
        }
        log.error("Lỗi không mong muốn", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorBody("server_error", "Có lỗi xảy ra, hãy thử lại sau", null));
    }
}
