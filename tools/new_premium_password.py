#!/usr/bin/env python3
"""Generates a new random 12-character password for the "Spotify Premium" menu and writes its
PBKDF2 hash into PremiumLock.java. The password itself is only printed, never stored."""
import hashlib
import pathlib
import re
import secrets
import string

SPECIAL = "!@#$%^&*-_=+?"
ALPHABET = string.ascii_letters + string.digits + SPECIAL
ITERATIONS = 120000


def generate() -> str:
    while True:
        pw = "".join(secrets.choice(ALPHABET) for _ in range(12))
        if (any(c.islower() for c in pw) and any(c.isupper() for c in pw)
                and any(c.isdigit() for c in pw) and any(c in SPECIAL for c in pw)):
            return pw


def main() -> None:
    password = generate()
    salt = secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, ITERATIONS, 32)
    path = pathlib.Path(__file__).resolve().parent.parent / "src/main/java/dev/delusional/sync/core/security/PremiumLock.java"
    text = path.read_text(encoding="utf-8")
    text = re.sub(r'SALT_HEX = "[0-9a-f]+"', f'SALT_HEX = "{salt.hex()}"', text)
    text = re.sub(r'HASH_HEX = "[0-9a-f]+"', f'HASH_HEX = "{digest.hex()}"', text)
    text = re.sub(r"ITERATIONS = \d+", f"ITERATIONS = {ITERATIONS}", text)
    path.write_text(text, encoding="utf-8")
    print("Новый пароль:", password)
    print("Хэш записан в", path)
    print("Пересобери мод (gradlew build), чтобы пароль заработал.")


if __name__ == "__main__":
    main()
