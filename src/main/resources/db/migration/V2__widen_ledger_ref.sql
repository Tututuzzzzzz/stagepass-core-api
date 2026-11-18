-- Mã tham chiếu dạng "WELCOME-<uuid>" dài 44 ký tự, vượt giới hạn 40 cũ.
ALTER TABLE wallet_ledger ALTER COLUMN ref TYPE VARCHAR(80);
