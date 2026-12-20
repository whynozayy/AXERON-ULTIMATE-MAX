# Optional AxManager bridge

AXERON APK 5.0.0 avoids guessing undocumented AxManager package names or IPC actions. The integration point is a versioned JSON file exchange.

Exported schema:

```json
{
  "schema": "axeron.snapshot.v1",
  "appVersion": "5.0.0",
  "capturedAt": 0,
  "device": {},
  "telemetry": {},
  "sessions": []
}
```

The APK can import an object-shaped JSON snapshot from a user-selected document and preserve it locally. It can export its current device profile, telemetry, and session history. This is optional interoperability, not live IPC and not automatic module execution.
