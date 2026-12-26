# Android background recording and recovery

## Service model
Use `RecordingService : Service` with `android:exported="false"`, `android:stopWithTask="false"`, candidate `android:foregroundServiceType="connectedDevice"` for ongoing interaction with an external network camera. Confirm applicability and permissions against current Android documentation and distribution policy before release; not a workaround for another service type. Declare INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE and FOREGROUND_SERVICE_CONNECTED_DEVICE where required; satisfy the connected-device prerequisite through a legitimate network permission/use (e.g. CHANGE_WIFI_MULTICAST_STATE for implemented ONVIF discovery, or CHANGE_NETWORK_STATE for actual network selection). Do not add permissions merely to bypass service requirements. Phase 0 must demonstrate a legitimate qualifying implementation, or block continuous recording release and document alternatives. No camera/mic foreground service for remote stream. Do not use dataSync/mediaProcessing for ongoing 24-hour capture: Android applies time limits to these service types. See references.

Start from a visible Activity after explicit Start action and permission checks. Promote immediately with ServiceCompat.startForeground, notification channel, valid type, before heavy work. Handle ForegroundServiceStartNotAllowedException/SecurityException and report user action needed. Ongoing notification (camera name/state, elapsed time, storage warning, Open/Stop); explicit immutable PendingIntents, unique request codes; no secrets. On API 33+ request POST_NOTIFICATIONS; if denied, explain visibility and task-manager behavior; for MVP require grant before starting as a product choice. API 37 target needs ACCESS_LOCAL_NETWORK runtime grant for direct LAN connections, including native TCP; request on user action, no broad scan before grant. Android 16 opt-in restriction test. Test revocation while recording and require explicit regrant. Use no MANAGE_EXTERNAL_STORAGE.

## State machine
Persist `desiredRecording` (true only after explicit start), `sessionId`, `lastCheckpointUtc`, `lastDurableEndUtc`, last error and restart policy. Distinguish desired state from actual runtime.
```
IDLE -> CONNECTING -> WAIT_KEYFRAME -> RECORDING
RECORDING -> RECONNECT_WAIT -> CONNECTING
CONNECTING/WAIT_KEYFRAME -> RECONNECT_WAIT (transient)
any active -> PAUSED_STORAGE / NEEDS_PERMISSION / AUTH_FAILED / UNSUPPORTED / FAILED
any active -> STOPPING -> IDLE
process death -> INTERRUPTED (inferred at next launch/restart)
```
Stop clears desired flag transactionally before cancellation and finalization. Errors requiring correction do not spin; user explicitly retries after correction. State includes per-camera worker generation; drop stale callbacks. A `RECORDING` badge requires recent video and successful write, not a service alone. During segment switch or brief interruption show actual phase.

## Lifecycle behavior
| Event | Required behavior |
|---|---|
| UI disposed, Activity recreated, task swipe | Recorder unaffected under normal supported OS behavior; detach view/preview only |
| Screen lock/Doze | FGS and bounded partial wake lock; monitor packets; no guarantee OS/network will remain available; test physical device |
| Wi-Fi loss/camera reboot | Close current valid segment, open gap, await connectivity, retry; no camera SD dependency |
| Wi-Fi without internet | Use route to selected LAN, not NET_CAPABILITY_VALIDATED as a prerequisite; avoid routing through cellular by mistake |
| System process kill | If eligible START_STICKY restart, inspect desired state and exit history, reconcile, restart safely; cannot guarantee timing or restart |
| User task-manager Stop / force-stop | Honor stop, no watchdog re-launch; detect REASON_USER_REQUESTED when available; clear desire/require explicit restart if ambiguous; no jobs/alarms bypass |
| Reboot | P1 opt-in after unlock, verify permitted FGS launch and prior stop; otherwise notification/manual launch; no direct-boot credential workaround |
| App update | Reconcile next permitted start; no promise uninterrupted service |
| Low storage | Finalize or quarantine, release active lease, pause, alert; manual resume after space restored MVP |
| Thermal critical / battery critical | Warn, drop optional snapshot/preview first; stop safely at critical OS threshold; no ignore thermal protections |

## Network, locks, watchdog
Use ConnectivityManager callbacks with lifecycle unregister; select reachable user-approved LAN/VPN routes, native socket binding only if tested using NDK network APIs; avoid globally binding process if possible. Never switch to arbitrary cellular/public endpoint. For native timeout use monotonic deadline plus atomic cancel in AVIOInterruptCB, test open/read/close. Track last valid video packet and last successful disk write independently (e.g. 10 s threshold, validated per stream). If write stalls while video arrives, classify storage failure, not network. A service-owned watchdog observes heartbeat every 2–5 s; no concurrent frees, no duplicate native sessions. Partial wake lock held only during active work, released on pause/stop/error; optional Wi-Fi lock only if measured necessary and supported; document battery cost. Do not request battery exemption automatically; guide user to settings if tests indicate need and policy permits. Avoid periodic exact alarms.

## Gap model and restart rules
Gap starts when last successfully persisted media ends (provisional while active); on recovery reconcile actual recovered duration and finalize gap to next segment start. Process death can be detected using persisted checkpoint/unfinished rows; use last durable media rather than assuming entire interval was captured. Clock adjustments mark uncertainty. Show requested recording vs actual coverage. `ApplicationExitInfo` is best effort and not a definitive cause on all devices; if unclear after interruption require user restart, not stealth restart. Resume on boot disabled by default. Never store footage before user permission/intent.

## Offline LAN routing
Track WAN validation, network route and actual camera packet health separately; unvalidated Wi-Fi may be the correct network. Observe Wi-Fi callbacks without a VALIDATED requirement, select a user-approved route and prove native socket routing on the target device. Wi-Fi no-internet prompts are user-controlled; do not override system preferences. No new foreground service starts solely for history sync after force-stop/boot; only permitted user-visible actions or active authorized service. History work cancels on Stop; no indefinite wake locks or background start tricks. See offline specification.


## v1.2 armed sessions
Service foreground eligibility must also cover ongoing camera event subscriptions while no clip is being written. Verify on real Android builds; no fake active-recording notification. Maintain aggregate notification (armed/recording/offline counts) and camera-specific states; service remains until last camera stopped. Wake lock justified by active monitoring/transport, bounded by explicit intent and released on final stop. Stop one cancels its event subscription, buffer, retry and writer only; stop all cancels every session. Reboot opt-in (P1) restores individual intent/mode only where allowed. Test 24h quiet event listener screen-off and simultaneous cameras. Network callbacks may affect several workers but reconnect independently with jitter; no global route rebinding that breaks another camera.

## v1.4 connection lifecycle
P0: listen for supported Wi-Fi/route changes and poll bounded endpoint/packet health; manual hotspot is OS/user-owned, its lifetime independent of the app. Do not assume tethered client routes are app-visible Networks. Guide users to disable hotspot auto-shutdown if supported and keep the phone charged; test screen-off, thermal and reconnect behavior. Invalidate route generation on address/interface change, cancel blocked native I/O and release only affected camera resources. Event feed loss opens unknown coverage; continuous opens media gap. Honor explicit stop/force-stop and permission denial. P1 app-controlled LocalOnlyHotspot reservation belongs to service, not Activity; no unauthorized restart. P2 USB detach and switch outage handled only if wired transport implemented. No background policy bypass.

## v1.5 background acceptance
Started foreground service remains alive with zero bound UI clients; onTaskRemoved and Activity.onDestroy must not issue Stop or clear desired intent. Release UI player/timers independently. Validate continuous and event-armed states separately with screen locked, recents swipe, quiet >6h then event, and manual hotspot with WAN off. Monitor actual packets/writes/events rather than service liveness. Test Doze and normal screen lock separately, document device battery settings, release locks on final stop. Honor explicit system Stop/force-stop; no restart bypass. See docs/16 and BG tests.
