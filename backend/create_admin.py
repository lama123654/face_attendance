# backend/create_admin.py
# Creates an admin account. The password is saved only as a bcrypt hash.

import getpass
import sys

import bcrypt
import pymysql

DB_HOST = "127.0.0.1"
DB_PORT = 3308
DB_NAME = "attendance_db"
DB_USER = "attendance_app"


def ask(label, max_length):
    """Keep asking until the answer is not empty and not too long."""
    while True:
        value = input(f"{label}: ").strip()
        if not value:
            print("  This can't be empty.")
        elif len(value) > max_length:
            print(f"  Please use {max_length} characters or fewer.")
        else:
            return value


def ask_new_password():
    """Ask for the new admin password twice, without showing it."""
    while True:
        password = getpass.getpass("Admin password (at least 8 characters): ")
        if len(password) < 8:
            print("  Too short.")
        elif len(password.encode("utf-8")) > 72:
            print("  Too long. bcrypt allows 72 bytes at most.")
        elif password != getpass.getpass("Type it again: "):
            print("  The two passwords don't match. Try again.")
        else:
            return password


def main():
    print("Typed passwords stay invisible. That is normal.\n")

    # 1. Connect with the limited database account, not root
    db_password = getpass.getpass(f"Database password for {DB_USER}: ")
    try:
        connection = pymysql.connect(
            host=DB_HOST, port=DB_PORT, user=DB_USER,
            password=db_password, database=DB_NAME, charset="utf8mb4",
        )
    except pymysql.MySQLError as error:
        sys.exit(f"Could not connect to the database: {error}")
    print("Connected to the database.\n")

    try:
        # 2. Ask for the admin's details
        full_name = ask("Full name", 100)
        username = ask("Username", 50)
        email = ask("Email", 150)
        password = ask_new_password()

        # 3. Turn the password into a hash, then save the account
        password_hash = bcrypt.hashpw(password.encode("utf-8"), bcrypt.gensalt()).decode("utf-8")
        with connection.cursor() as cursor:
            cursor.execute(
                "INSERT INTO admins (full_name, username, email, password_hash) "
                "VALUES (%s, %s, %s, %s)",
                (full_name, username, email, password_hash),
            )
        connection.commit()
        print(f"\nAdmin '{username}' was created.")
    except pymysql.err.IntegrityError:
        sys.exit(f"\nThe username '{username}' already exists. Choose another one.")
    except pymysql.MySQLError as error:
        sys.exit(f"\nThe admin was not saved: {error}")
    finally:
        connection.close()


if __name__ == "__main__":
    main()
