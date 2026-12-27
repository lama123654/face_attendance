# backend/test_face_api.py
# Tests the face enrollment and kiosk APIs with made-up face data,
# because pasting 5 lists of 128 numbers into Swagger is impractical.
# Run it while the server is running. It uses no extra packages.

import getpass
import json
import random
import urllib.error
import urllib.request

API = "http://127.0.0.1:8000"


def read_json(raw):
    try:
        return json.loads(raw)
    except ValueError:  # e.g. "Internal Server Error" as plain text
        return {"detail": raw.decode(errors="replace")}


def call(method, path, token=None, body=None):
    request = urllib.request.Request(API + path, method=method)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", f"Bearer {token}")
    data = json.dumps(body).encode() if body is not None else None
    try:
        with urllib.request.urlopen(request, data) as response:
            return response.status, read_json(response.read())
    except urllib.error.HTTPError as error:
        return error.code, read_json(error.read())
    except urllib.error.URLError:
        raise SystemExit("Can't reach the server. Start it with run.py first.")


def check(name, got, expected):
    result = "PASS" if got == expected else "FAIL"
    print(f"[{result}] {name}: got {got}, expected {expected}")
    return got == expected


def fake_samples(size=128):
    return [{"sample_number": n, "embedding": [random.uniform(-1, 1) for _ in range(size)]}
            for n in range(1, 6)]


def main():
    username = input("Admin username: ").strip()
    password = getpass.getpass("Admin password (invisible): ")
    code = input("Employee ID to test with (e.g. EMP001): ").strip().upper()
    number = code.replace("EMP", "")
    if not number.isdigit():
        return print("Please type an Employee ID such as EMP001.")
    employee_id = int(number)

    status, body = call("POST", "/auth/admin/login", body={"username": username, "password": password})
    if not check("Admin login", status, 200):
        return print("Stopping: check the username and password.")
    admin = body["access_token"]

    print()
    status, _ = call("POST", f"/face/enroll/{employee_id}", body={"model_version": "test", "samples": fake_samples()})
    check("Enroll without login is refused", status, 401)

    bad = fake_samples()
    bad[4]["sample_number"] = 1
    status, _ = call("POST", f"/face/enroll/{employee_id}", admin, {"model_version": "test", "samples": bad})
    check("Duplicate sample numbers are refused", status, 422)

    status, body = call("POST", f"/face/enroll/{employee_id}", admin, {"model_version": "test-v1", "samples": fake_samples()})
    if not check("Enroll 5 samples", status, 200):
        return print(f"Stopping: {body.get('detail')}")
    check("Status says enrolled", body.get("enrolled"), True)

    status, body = call("POST", f"/face/enroll/{employee_id}", admin, {"model_version": "test-v2", "samples": fake_samples()})
    check("Enroll again replaces old samples", (status, body.get("sample_count")), (200, 5))

    print()
    status, _ = call("GET", "/face/templates", admin)
    check("Admin token can't download templates", status, 403)

    status, body = call("POST", "/kiosk/activate", admin)
    check("Activate kiosk", status, 200)
    kiosk = body["kiosk_token"]

    status, body = call("GET", "/face/templates", kiosk)
    check("Kiosk downloads templates", status, 200)
    mine = [t for t in body if t["employee_id"] == employee_id]
    check("Employee has 5 samples of 128 numbers",
          [len(e) for e in mine[0]["embeddings"]] if mine else None, [128] * 5)

    print()
    status, body = call("DELETE", f"/face/enroll/{employee_id}", admin)
    check("Remove test samples", (status, body.get("sample_count")), (200, 0))
    print("\nTest face data was removed. The kiosk token above was only for this test.")


if __name__ == "__main__":
    main()
