-- Способы связи с authenticator (internal, hybrid, usb...), которые браузер вернул при регистрации.
-- По ним браузер сразу открывает нужный механизм и не спрашивает, где искать ключ.
ALTER TABLE passkey_credentials ADD COLUMN transports VARCHAR(255);
