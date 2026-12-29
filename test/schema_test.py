"""Check the committed first Room schema against camera and privacy contracts."""

import json
from pathlib import Path


schema = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/1.json").read_text()
)
assert schema["database"]["version"] == 1
entities = {item["tableName"]: item for item in schema["database"]["entities"]}
camera = entities["camera"]
columns = {field["columnName"] for field in camera["fields"]}
assert camera["primaryKey"]["columnNames"] == ["id"]
assert {"id", "name", "host", "port", "path", "username", "credentialRef"} <= columns
assert "password" not in {column.lower() for column in columns}
assert "secret" not in {column.lower() for column in columns}
