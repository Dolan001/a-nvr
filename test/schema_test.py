"""Check the committed first Room schema against camera and privacy contracts."""

import json
from pathlib import Path


schema = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/14.json").read_text()
)
prior_cleanup = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/13.json").read_text()
)
assert prior_cleanup["database"]["version"] == 13
prior_archive = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/12.json").read_text()
)
assert prior_archive["database"]["version"] == 12
prior_preview = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/11.json").read_text()
)
assert prior_preview["database"]["version"] == 11
prior_reason = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/10.json").read_text()
)
assert prior_reason["database"]["version"] == 10
prior_interval = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/9.json").read_text()
)
assert prior_interval["database"]["version"] == 9
prior_image = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/8.json").read_text()
)
assert prior_image["database"]["version"] == 8
prior_mode = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/7.json").read_text()
)
assert prior_mode["database"]["version"] == 7
prior_capability = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/6.json").read_text()
)
assert prior_capability["database"]["version"] == 6
prior_policy = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/5.json").read_text()
)
assert prior_policy["database"]["version"] == 5
previous = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/1.json").read_text()
)
assert previous["database"]["version"] == 1
intermediate = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/2.json").read_text()
)
assert intermediate["database"]["version"] == 2
prior_recording = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/3.json").read_text()
)
assert prior_recording["database"]["version"] == 3
prior_boundary = json.loads(
    Path("android/app/schemas/com.example.a_nvr.ANvrDatabase/4.json").read_text()
)
assert prior_boundary["database"]["version"] == 4
assert schema["database"]["version"] == 14
entities = {item["tableName"]: item for item in schema["database"]["entities"]}
camera = entities["camera"]
columns = {field["columnName"] for field in camera["fields"]}
assert "archivedUtc" in columns
assert "archivedUtc" not in {field["columnName"] for field in
                             prior_archive["database"]["entities"][0]["fields"]}
assert camera["primaryKey"]["columnNames"] == ["id"]
assert {"id", "name", "host", "port", "path", "username", "credentialRef"} <= columns
assert "password" not in {column.lower() for column in columns}
assert "secret" not in {column.lower() for column in columns}
cleanup_columns = {field["columnName"] for field in
                   entities["media_cleanup_operation"]["fields"]}
assert {"id", "cameraId", "state", "deletedVideo", "deletedImages",
        "baselineDeletedVideo", "baselineDeletedImages", "remainingFiles",
        "unknownFiles", "inventoryTruncated"} <= cleanup_columns
assert {"recorder_intent", "recording_session", "recording_segment", "recording_gap"} <= set(entities)
intent_columns = {field["columnName"] for field in entities["recorder_intent"]["fields"]}
assert {"cameraId", "desired", "mode", "state", "activeSessionId", "lastDurableEndUtc"} <= intent_columns
segment = entities["recording_segment"]
assert segment["primaryKey"]["columnNames"] == ["id"]
segment_columns = {field["columnName"] for field in segment["fields"]}
assert {"cameraId", "sessionId", "relativePath", "state", "pinned", "startUtc", "endUtc"} <= segment_columns
assert {"origin", "captureTimeCertainty"} <= segment_columns
assert "password" not in {column.lower() for column in segment_columns}
boundary = entities["recording_boundary"]
boundary_columns = {field["columnName"] for field in boundary["fields"]}
assert {"cameraId", "sessionId", "previousSegmentId", "nextSegmentId",
        "sourceDtsDeltaUs", "decision"} <= boundary_columns
policy_columns = {field["columnName"] for field in entities["recorder_policy"]["fields"]}
assert {"cameraId", "segmentSeconds", "quotaBytes", "reserveBytes",
        "retentionDays", "mode", "snapshotIntervalSeconds", "videoEnabled",
        "imageEnabled"} <= policy_columns
capability_columns = {field["columnName"] for field in entities["camera_capability"]["fields"]}
assert {"cameraId", "checkedUtc", "connectionUpdatedUtc", "videoCodec",
        "width", "height", "estimatedBitrate", "mainOk"} <= capability_columns
assert "password" not in {column.lower() for column in capability_columns}
preview_columns = {field["columnName"] for field in entities["camera_preview"]["fields"]}
assert {"cameraId", "path", "connectionUpdatedUtc", "state", "checkedUtc"} <= preview_columns
assert "password" not in {column.lower() for column in preview_columns}
image_columns = {field["columnName"] for field in entities["snapshot"]["fields"]}
assert {"id", "cameraId", "relativePath", "state", "capturedUtc", "byteSize",
        "width", "height", "pinned", "source", "errorCode",
        "captureReason"} <= image_columns
assert "password" not in {column.lower() for column in image_columns}
