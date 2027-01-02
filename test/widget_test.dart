import 'dart:async';

import 'package:a_nvr/main.dart';
import 'package:a_nvr/camera_recordings_screen.dart';
import 'package:a_nvr/camera_recording_settings_screen.dart';
import 'package:a_nvr/camera_gaps_screen.dart';
import 'package:a_nvr/camera_setup_screen.dart';
import 'package:a_nvr/camera_snapshots_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('a_nvr/phase0');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() => messenger.setMockMethodCallHandler(channel, null));

  testWidgets('shows unverified state and native writer readiness', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroEnvironment') {
        return <String, Object?>{'androidApi': 31, 'ffmpegLoaded': true};
      }
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    expect(find.text('Recording unverified'), findsOneWidget);
    expect(find.text('Android API 31'), findsOneWidget);
    expect(find.text('Native writer libraries loaded'), findsOneWidget);
    expect(find.text('Capture state: IDLE'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'RTSP path, beginning with /'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    final pathField = tester.widget<TextField>(
      find.widgetWithText(TextField, 'RTSP path, beginning with /'),
    );
    expect(pathField.controller?.text, '/cam/realmonitor?channel=1&subtype=0');
  });

  testWidgets('visible state updates from native service without polling', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'RUNNING_UNVERIFIED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    expect(find.text('Capture state: RUNNING_UNVERIFIED'), findsOneWidget);
    expect(
      find.text(
        'Test in progress; no clip result yet. Motion alerts from other camera apps do not control this test.',
      ),
      findsOneWidget,
    );
    await messenger.handlePlatformMessage(
      'a_nvr/phase0',
      const StandardMethodCodec().encodeMethodCall(
        const MethodCall('phaseZeroStateChanged', 'CONTAINER_METADATA_OK'),
      ),
      null,
    );
    await tester.pumpAndSettle();
    expect(find.text('Capture state: CONTAINER_METADATA_OK'), findsOneWidget);
  });

  testWidgets('returning to A-NVR refreshes the native result', (tester) async {
    var state = 'RUNNING_UNVERIFIED';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return state;
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    expect(find.text('Capture state: RUNNING_UNVERIFIED'), findsOneWidget);
    state = 'CONTAINER_METADATA_OK';
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(find.text('Capture state: CONTAINER_METADATA_OK'), findsOneWidget);
  });

  testWidgets('interrupted native test is not shown as a completed clip', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'INTERRUPTED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    expect(find.text('Capture state: INTERRUPTED'), findsOneWidget);
    expect(find.text('Recording unverified'), findsOneWidget);
    expect(
      find.text(
        'Capture was interrupted. Any private .mkv.part file remains untrusted.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('local port probe reports reachability without claiming RTSP', (
    tester,
  ) async {
    Map<dynamic, dynamic>? sent;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeLocalRtspPorts') {
        sent = call.arguments as Map;
        return 'OPEN_PORTS:554,80,8899';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '192.168.1.2',
    );
    await tester.scrollUntilVisible(
      find.text('Check typed camera local ports'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Check typed camera local ports'));
    await tester.pumpAndSettle();
    expect(sent?['host'], '192.168.1.2');
    expect(
      find.text(
        'Open local TCP ports: 554, 80, 8899. An open port does not prove RTSP or ONVIF.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('ONVIF service advertisement does not claim real events', (
    tester,
  ) async {
    Map<dynamic, dynamic>? sent;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeOnvifEventService') {
        sent = call.arguments as Map;
        return 'EVENT_SERVICE_ADVERTISED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '10.0.0.20',
    );
    await tester.scrollUntilVisible(
      find.text('Check camera ONVIF event service'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    expect(sent?['host'], '10.0.0.20');
    expect(
      find.text(
        'Camera advertises an ONVIF event service. Topics and actual camera events are not yet verified.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('standard ONVIF path auth remains unverified', (tester) async {
    Map<dynamic, dynamic>? sent;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeStandardOnvifPath') {
        sent = call.arguments as Map;
        return 'STANDARD_AUTH_REQUIRED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '10.0.0.20',
    );
    await tester.scrollUntilVisible(
      find.text('Check standard local ONVIF path'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    expect(sent?['host'], '10.0.0.20');
    expect(
      find.text(
        'The standard device path asked for authentication. ONVIF and event capability remain unverified.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('standard ONVIF timeout remains unknown', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeStandardOnvifPath') return 'STANDARD_TIMEOUT';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check standard local ONVIF path'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'The standard port-80 ONVIF request timed out. Event capability remains unknown.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('local HTTP policy failure stays distinct from camera failure', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeStandardOnvifPath') {
        return 'STANDARD_HTTP_DISABLED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check standard local ONVIF path'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check standard local ONVIF path'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Android blocked local HTTP for this build. Event capability remains unknown.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('missing ONVIF reply leaves event capability unknown', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeOnvifEventService') return 'NO_ONVIF_REPLY';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check camera ONVIF event service'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'The selected camera did not answer this ONVIF discovery check. Event capability remains unknown.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('ONVIF reply with another host is not contacted or trusted', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeOnvifEventService') {
        return 'ONVIF_REPLY_DIFFERENT_HOST';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check camera ONVIF event service'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check camera ONVIF event service'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'The camera advertised a device address different from the selected endpoint. A-NVR did not contact it; event capability remains unknown.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('manual refresh confirms an unchanged native state', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'RUNNING_UNVERIFIED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Refresh test result'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Refresh test result'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Refresh test result'));
    await tester.pumpAndSettle();
    expect(
      find.text('Latest native result: RUNNING_UNVERIFIED.'),
      findsOneWidget,
    );
  });

  testWidgets('start sends credentials but does not display them', (
    tester,
  ) async {
    Map<dynamic, dynamic>? captured;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroEnvironment') return null;
      if (call.method == 'getPhaseZeroState') return 'QUEUED';
      if (call.method == 'startPhaseZero') {
        captured = call.arguments as Map;
        return 'QUEUED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '192.168.1.2',
    );
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'RTSP path, beginning with /'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'RTSP path, beginning with /'),
      '/stream',
    );
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera password'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera password'),
      'private-test-value',
    );
    tester.testTextInput.hide();
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    expect(captured?['password'], 'private-test-value');
    expect(captured?['routeMode'], 'WIFI_LAN');
    expect(captured?['durationSeconds'], 30);
    expect(find.text('private-test-value'), findsNothing);
    expect(
      find.text('Test request accepted. Capture state: QUEUED.'),
      findsOneWidget,
    );
    expect(find.text('Refresh test result'), findsOneWidget);
  });

  testWidgets('save camera setup clears password and lists names only', (
    tester,
  ) async {
    Map<dynamic, dynamic>? saved;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return saved == null
            ? <Map<String, Object?>>[]
            : <Map<String, Object?>>[
                {'cameraId': 'synthetic-id', 'name': 'Imou Ranger 2'},
              ];
      }
      if (call.method == 'saveCamera') {
        saved = call.arguments as Map;
        return <String, Object?>{
          'cameraId': 'synthetic-id',
          'name': 'Imou Ranger 2',
        };
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '192.168.1.25',
    );
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera username'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera username'),
      'device',
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera password'),
      'synthetic-secret',
    );
    tester.testTextInput.hide();
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Save camera setup securely'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Save camera setup securely'));
    await tester.pumpAndSettle();
    expect(saved?['host'], '192.168.1.25');
    expect(saved?['password'], 'synthetic-secret');
    expect(find.text('synthetic-secret'), findsNothing);
    expect(find.text('Saved camera setups: Imou Ranger 2'), findsOneWidget);
  });

  testWidgets('saved-camera test sends only camera ID and length', (
    tester,
  ) async {
    Map<dynamic, dynamic>? request;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': 'synthetic-id', 'name': 'Imou Ranger 2'},
        ];
      }
      if (call.method == 'startSavedCameraTest') {
        request = call.arguments as Map;
        return 'QUEUED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Test saved Imou Ranger 2 for selected length'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Test saved Imou Ranger 2 for selected length'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Test saved Imou Ranger 2 for selected length'));
    await tester.pumpAndSettle();
    expect(request, {'cameraId': 'synthetic-id', 'durationSeconds': 30});
    expect(find.textContaining('Saved-camera test accepted.'), findsOneWidget);
    await messenger.handlePlatformMessage(
      'a_nvr/phase0',
      const StandardMethodCodec().encodeMethodCall(
        const MethodCall('phaseZeroStateChanged', 'SAVED_CAMERA_UNAVAILABLE'),
      ),
      null,
    );
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Saved camera setup or device login is unavailable. Re-enter it on the phone.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('continuous controls use only the selected camera ID', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? started;
    Map<dynamic, dynamic>? stopped;
    Map<dynamic, dynamic>? played;
    Map<dynamic, dynamic>? live;
    var state = 'IDLE';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2'},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {
          'state': state,
          'active': state == 'WRITING_UNVERIFIED',
          'readySegments': 0,
          'contiguousRotations': 2,
          'sourceDiscontinuities': 0,
          'reconnectGaps': 1,
          'largestBoundaryDeltaUs': 33333,
        };
      }
      if (call.method == 'startContinuousRecording') {
        started = call.arguments as Map;
        state = 'WRITING_UNVERIFIED';
        return 'START_ACCEPTED';
      }
      if (call.method == 'startSavedCameraLive') {
        live = call.arguments as Map;
        return 'OPENED';
      }
      if (call.method == 'stopContinuousRecording') {
        stopped = call.arguments as Map;
        state = 'STOPPED';
        return 'STOP_ACCEPTED';
      }
      if (call.method == 'playNewestContinuousSegment') {
        played = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Live Imou Ranger 2'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await Scrollable.ensureVisible(
      tester.element(find.text('Live Imou Ranger 2')),
      alignment: 0.5,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Live Imou Ranger 2'));
    await tester.pumpAndSettle();
    expect(live, {'cameraId': cameraId});
    await tester.scrollUntilVisible(
      find.text('Start Imou Ranger 2 capture'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Start Imou Ranger 2 capture'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start Imou Ranger 2 capture'));
    await tester.pumpAndSettle();
    expect(started, {'cameraId': cameraId});
    await tester.scrollUntilVisible(
      find.textContaining('WRITING_UNVERIFIED'),
      -100,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.textContaining('WRITING_UNVERIFIED'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.textContaining('Same-session rotations: 2'),
      100,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      find.textContaining('largest source DTS step: 33 ms'),
      findsOneWidget,
    );
    expect(find.textContaining('reconnect gaps: 1'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Stop Imou Ranger 2 continuous test'),
      120,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Stop Imou Ranger 2 continuous test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Stop Imou Ranger 2 continuous test'));
    await tester.pumpAndSettle();
    expect(stopped, {'cameraId': cameraId});
    await tester.scrollUntilVisible(
      find.textContaining('STOPPED'),
      -100,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.textContaining('STOPPED'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Play newest verified Imou Ranger 2 segment'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Play newest verified Imou Ranger 2 segment'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Play newest verified Imou Ranger 2 segment'));
    await tester.pumpAndSettle();
    expect(played, {'cameraId': cameraId});
    await tester.scrollUntilVisible(
      find.text('Refresh Imou Ranger 2 recorder state'),
      -100,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Refresh Imou Ranger 2 recorder state'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Refresh Imou Ranger 2 recorder state'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(
      find.text('Native recorder: STOPPED; verified segments: 0.'),
      findsWidgets,
    );
  });

  testWidgets('manual image request carries only the saved camera ID', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    const imageId = '123e4567-e89b-12d3-a456-426614174003';
    Map<dynamic, dynamic>? requested;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'STOPPED', 'active': false, 'readySegments': 0};
      }
      if (call.method == 'captureSavedSnapshot') {
        requested = call.arguments as Map;
        return {'imageId': imageId, 'state': 'QUEUED'};
      }
      if (call.method == 'getSavedSnapshotStatus') {
        return {'state': 'READY', 'width': 1280, 'height': 720};
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Capture one Imou image'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Capture one Imou image'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Capture one Imou image'));
    await tester.pump();
    expect(requested, {'cameraId': cameraId});
    await tester.pump(const Duration(seconds: 1));
    await tester.pump();
    expect(find.textContaining('Camera image saved privately'), findsOneWidget);
  });

  testWidgets('recorder refresh shows progress and a bounded timeout', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    final pending = Completer<Map<String, Object?>>();
    var hang = false;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2'},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        if (hang) return pending.future;
        return {'state': 'STOPPED', 'active': false, 'readySegments': 2};
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Refresh Imou Ranger 2 recorder state'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Refresh Imou Ranger 2 recorder state'),
    );
    await Scrollable.ensureVisible(
      tester.element(find.text('Refresh Imou Ranger 2 recorder state')),
      alignment: 0.5,
    );
    await tester.pumpAndSettle();
    hang = true;
    await tester.tap(find.text('Refresh Imou Ranger 2 recorder state'));
    await tester.pump();
    expect(find.text('Refreshing native recorder state…'), findsOneWidget);
    await tester.pump(const Duration(seconds: 9));
    await tester.pump();
    expect(find.text('Recording status timed out.'), findsWidgets);
  });

  testWidgets('Off camera has no continuous Start action', (tester) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    var starts = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {
            'cameraId': cameraId,
            'name': 'Imou Ranger 2',
            'enabled': true,
            'mode': 'OFF',
          },
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'STOPPED', 'active': false, 'readySegments': 2};
      }
      if (call.method == 'startContinuousRecording') starts++;
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start Imou Ranger 2 capture'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    final startButton = tester.widget<OutlinedButton>(
      find.widgetWithText(OutlinedButton, 'Start Imou Ranger 2 capture'),
    );
    expect(startButton.onPressed, isNull);
    expect(find.text('Capture mode: Off'), findsOneWidget);
    expect(starts, 0);
  });

  testWidgets('image-only camera can start without enabling video', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? started;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {
            'cameraId': cameraId,
            'name': 'Imou Ranger 2',
            'enabled': true,
            'mode': 'CONTINUOUS',
            'videoEnabled': false,
            'imageEnabled': true,
            'snapshotIntervalSeconds': 10,
          },
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'IMAGE_ONLY', 'active': true, 'readySegments': 0};
      }
      if (call.method == 'startContinuousRecording') {
        started = call.arguments as Map;
        return 'START_ACCEPTED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start Imou Ranger 2 capture'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Capture mode: Scheduled images'), findsOneWidget);
    await tester.tap(find.text('Start Imou Ranger 2 capture'));
    await tester.pumpAndSettle();
    expect(started, {'cameraId': cameraId});
  });

  testWidgets('recordings library pages and plays only the selected camera', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    const segmentId = '123e4567-e89b-12d3-a456-426614174001';
    Map<dynamic, dynamic>? listed;
    Map<dynamic, dynamic>? played;
    Map<dynamic, dynamic>? protected;
    Map<dynamic, dynamic>? deleted;
    Map<dynamic, dynamic>? exported;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSegments') {
        listed = call.arguments as Map;
        return <Map<String, Object?>>[
          {
            'segmentId': segmentId,
            'startUtc': 1800000000000,
            'durationMs': 31000,
            'byteSize': 102400,
            'state': 'READY',
            'pinned': false,
          },
        ];
      }
      if (call.method == 'playContinuousSegment') {
        played = call.arguments as Map;
        return 'OPENED';
      }
      if (call.method == 'setContinuousSegmentPinned') {
        protected = call.arguments as Map;
        return 'UPDATED';
      }
      if (call.method == 'deleteContinuousSegment') {
        deleted = call.arguments as Map;
        return 'DELETED';
      }
      if (call.method == 'exportContinuousSegment') {
        exported = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraRecordingsScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(listed, {'cameraId': cameraId, 'limit': 50});
    expect(find.textContaining('31 s'), findsOneWidget);
    await tester.tap(find.byType(ListTile).first);
    await tester.pumpAndSettle();
    expect(played, {'cameraId': cameraId, 'segmentId': segmentId});
    await tester.tap(find.byTooltip('Recording actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Export recording'));
    await tester.pumpAndSettle();
    expect(exported, {'cameraId': cameraId, 'segmentId': segmentId});
    await tester.tap(find.byTooltip('Recording actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Pin recording'));
    await tester.pumpAndSettle();
    expect(protected, {
      'cameraId': cameraId,
      'segmentId': segmentId,
      'pinned': true,
    });
    expect(find.textContaining('Pinned'), findsOneWidget);
    await tester.tap(find.byTooltip('Recording actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Unpin recording'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Unpin'));
    await tester.pumpAndSettle();
    expect(protected?['pinned'], false);
    await tester.tap(find.byTooltip('Recording actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete recording'));
    await tester.pumpAndSettle();
    expect(deleted, isNull);
    await tester.tap(find.text('Delete recording').last);
    await tester.pumpAndSettle();
    expect(deleted, {'cameraId': cameraId, 'segmentId': segmentId});
    expect(find.byType(ListTile), findsNothing);
  });

  testWidgets('recordings day filter stays scoped and resets its page', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    final requests = <Map<dynamic, dynamic>>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSegments') {
        requests.add(call.arguments as Map);
        return <Map<String, Object?>>[];
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraRecordingsScreen(cameraId: cameraId, cameraName: 'Imou'),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Filter by day'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    final filtered = requests.last;
    expect(filtered['cameraId'], cameraId);
    expect(filtered['limit'], 50);
    expect(filtered['beforeId'], isNull);
    final day = DateTime.now();
    expect(
      filtered['fromUtc'],
      DateTime(day.year, day.month, day.day).millisecondsSinceEpoch,
    );
    expect(
      filtered['toUtc'],
      DateTime(day.year, day.month, day.day + 1).millisecondsSinceEpoch,
    );
    await tester.tap(find.text('All dates'));
    await tester.pumpAndSettle();
    expect(requests.last, {'cameraId': cameraId, 'limit': 50});
  });

  testWidgets('private images list and open stay scoped to one camera', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    const imageId = '123e4567-e89b-12d3-a456-426614174003';
    Map<dynamic, dynamic>? listed;
    Map<dynamic, dynamic>? opened;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSnapshots') {
        listed = call.arguments as Map;
        return <Map<String, Object?>>[
          {
            'imageId': imageId,
            'capturedUtc': 1800000000000,
            'byteSize': 10240,
            'width': 1280,
            'height': 720,
            'pinned': false,
          },
        ];
      }
      if (call.method == 'openCameraSnapshot') {
        opened = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSnapshotsScreen(cameraId: cameraId, cameraName: 'Imou'),
      ),
    );
    await tester.pumpAndSettle();
    expect(listed, {'cameraId': cameraId, 'limit': 50});
    expect(find.textContaining('1280 × 720'), findsOneWidget);
    final thumbnail = tester.widget<AndroidView>(
      find.byKey(const ValueKey('thumbnail-$imageId')),
    );
    expect(thumbnail.creationParams, {
      'cameraId': cameraId,
      'imageId': imageId,
    });
    await tester.tap(find.byKey(const ValueKey('thumbnail-$imageId')));
    await tester.pumpAndSettle();
    expect(opened, {'cameraId': cameraId, 'imageId': imageId});
  });

  testWidgets('image protection and confirmed delete use camera ownership', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    const imageId = '123e4567-e89b-12d3-a456-426614174003';
    final actions = <MethodCall>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSnapshots') {
        return <Map<String, Object?>>[
          {
            'imageId': imageId,
            'capturedUtc': 1800000000000,
            'byteSize': 10240,
            'width': 1280,
            'height': 720,
            'pinned': false,
          },
        ];
      }
      actions.add(call);
      return call.method == 'deleteCameraSnapshot' ? 'DELETED' : 'UPDATED';
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSnapshotsScreen(cameraId: cameraId, cameraName: 'Imou'),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Image actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Export image locally'));
    await tester.pumpAndSettle();
    expect(actions.last.method, 'exportCameraSnapshot');
    expect(actions.last.arguments, {'cameraId': cameraId, 'imageId': imageId});
    await tester.tap(find.byTooltip('Image actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Pin image'));
    await tester.pumpAndSettle();
    expect(actions.last.method, 'setCameraSnapshotPinned');
    expect(actions.last.arguments, {
      'cameraId': cameraId,
      'imageId': imageId,
      'pinned': true,
    });
    expect(find.textContaining('Pinned'), findsOneWidget);
    await tester.tap(find.byTooltip('Image actions'));
    await tester.pumpAndSettle();
    expect(find.text('Delete image'), findsNothing);
    await tester.tap(find.text('Unpin image'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Unpin'));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Image actions'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete image'));
    await tester.pumpAndSettle();
    expect(actions.any((call) => call.method == 'deleteCameraSnapshot'), false);
    await tester.tap(find.text('Delete image').last);
    await tester.pumpAndSettle();
    expect(actions.last.method, 'deleteCameraSnapshot');
    expect(actions.last.arguments, {'cameraId': cameraId, 'imageId': imageId});
  });

  testWidgets('image day filter stays inside the selected camera', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    final pages = <Map<dynamic, dynamic>>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSnapshots') {
        pages.add(call.arguments as Map);
        return <Map<String, Object?>>[];
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSnapshotsScreen(cameraId: cameraId, cameraName: 'Imou'),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Filter images by day'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    final today = DateTime.now();
    expect(pages.last, {
      'cameraId': cameraId,
      'limit': 50,
      'fromUtc': DateTime(
        today.year,
        today.month,
        today.day,
      ).millisecondsSinceEpoch,
      'toUtc': DateTime(
        today.year,
        today.month,
        today.day + 1,
      ).millisecondsSinceEpoch,
    });
    await tester.tap(find.text('All dates'));
    await tester.pumpAndSettle();
    expect(pages.last, {'cameraId': cameraId, 'limit': 50});
  });

  testWidgets('image source filter stays scoped and clears its cursor', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    final pages = <Map<dynamic, dynamic>>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraSnapshots') {
        pages.add(call.arguments as Map);
        return <Object>[];
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSnapshotsScreen(cameraId: cameraId, cameraName: 'Imou'),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('All image sources'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Scheduled images').last);
    await tester.pumpAndSettle();
    expect(pages.last, {
      'cameraId': cameraId,
      'limit': 50,
      'captureReason': 'INTERVAL',
    });
    await tester.tap(find.text('Scheduled images'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('All image sources').last);
    await tester.pumpAndSettle();
    expect(pages.last, {'cameraId': cameraId, 'limit': 50});
  });

  testWidgets('coverage gaps page stays scoped to its camera', (tester) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    const gapId = '123e4567-e89b-12d3-a456-426614174002';
    Map<dynamic, dynamic>? listed;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'listCameraGaps') {
        listed = call.arguments as Map;
        return <Map<String, Object?>>[
          {
            'gapId': gapId,
            'startUtc': 1800000000000,
            'endUtc': 1800000060000,
            'reason': 'RECONNECT',
            'certainty': 'RECEIPT_TIME',
          },
        ];
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraGapsScreen(cameraId: cameraId, cameraName: 'Imou Ranger 2'),
      ),
    );
    await tester.pumpAndSettle();
    expect(listed, {'cameraId': cameraId, 'limit': 50});
    expect(find.textContaining('60 s'), findsOneWidget);
    expect(
      find.textContaining('Camera connection interrupted'),
      findsOneWidget,
    );
    expect(
      find.textContaining('no verified recording coverage'),
      findsOneWidget,
    );
  });

  testWidgets('camera setup keeps immutable ID through rename and disable', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? saved;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'updateSavedCamera') {
        saved = call.arguments as Map;
        return 'UPDATED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
          enabled: true,
        ),
      ),
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera display name'),
      'Front camera',
    );
    await tester.tap(find.byType(SwitchListTile));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Save camera setup'));
    await tester.pumpAndSettle();
    expect(find.text('Disable saved camera?'), findsOneWidget);
    expect(saved, isNull);
    await tester.tap(find.text('Disable camera'));
    await tester.pumpAndSettle();
    expect(saved, {
      'cameraId': cameraId,
      'name': 'Front camera',
      'enabled': false,
    });
  });

  testWidgets('saved connection edit sends ID and clears new password', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? changed;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getSavedCameraConnection') {
        return {
          'host': '10.0.0.2',
          'port': 554,
          'path': '/synthetic',
          'username': 'fixture',
        };
      }
      if (call.method == 'getSavedCameraCapability') {
        return {
          'status': 'VERIFIED_FIRST_FRAME',
          'videoCodec': 'H264',
          'width': 1280,
          'height': 720,
        };
      }
      if (call.method == 'updateSavedCameraConnection') {
        changed = call.arguments as Map;
        return 'UPDATED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
          enabled: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('H264, 1280 × 720'), findsOneWidget);
    final password = find.widgetWithText(
      TextField,
      'New camera device password',
    );
    await tester.scrollUntilVisible(
      password,
      150,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(password, 'synthetic-new-secret');
    await tester.scrollUntilVisible(
      find.text('Save camera connection'),
      120,
      scrollable: find.byType(Scrollable).first,
    );
    await Scrollable.ensureVisible(
      tester.element(find.text('Save camera connection')),
      alignment: 0.5,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Save camera connection'));
    await tester.pumpAndSettle();
    expect(changed, {
      'cameraId': cameraId,
      'host': '10.0.0.2',
      'port': 554,
      'path': '/synthetic',
      'username': 'fixture',
      'password': 'synthetic-new-secret',
    });
    expect(tester.widget<TextField>(password).controller?.text, isEmpty);
    await tester.scrollUntilVisible(
      find.textContaining('Stream capability: unknown'),
      -180,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.textContaining('Stream capability: unknown'), findsOneWidget);
  });

  testWidgets('saved ONVIF probe sends only camera ID and labels advertisement', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? request;
    Map<dynamic, dynamic>? topicRequest;
    Map<dynamic, dynamic>? liveRequest;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getSavedCameraConnection') {
        return {
          'host': '10.0.0.2',
          'port': 554,
          'path': '/synthetic',
          'username': 'fixture',
        };
      }
      if (call.method == 'probeSavedOnvifEvents') {
        request = call.arguments as Map;
        return 'EVENT_SERVICE_ADVERTISED';
      }
      if (call.method == 'probeSavedOnvifTopics') {
        topicRequest = call.arguments as Map;
        return 'EVENT_TOPICS_ADVERTISED';
      }
      if (call.method == 'probeSavedOnvifLiveEvents') {
        liveRequest = call.arguments as Map;
        return 'MOTION_START';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
          enabled: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check saved camera ONVIF events'),
      150,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Check saved camera ONVIF events'));
    await tester.pumpAndSettle();
    expect(request, {'cameraId': cameraId});
    expect(find.textContaining('Real event topics and transitions'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Check saved camera event topics'),
      120,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Check saved camera event topics'));
    await tester.pumpAndSettle();
    expect(topicRequest, {'cameraId': cameraId});
    expect(find.textContaining('A real motion transition'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Listen for camera events (30 seconds)'),
      120,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Listen for camera events (30 seconds)'));
    await tester.pumpAndSettle();
    expect(liveRequest, {'cameraId': cameraId});
    expect(find.textContaining('motion START received'), findsOneWidget);
  });

  testWidgets('separate preview candidate and check keep the camera ID', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? saved;
    Map<dynamic, dynamic>? checked;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getSavedPreviewPath') {
        return {'saved': false, 'state': 'UNKNOWN'};
      }
      if (call.method == 'setSavedPreviewPath') {
        saved = call.arguments as Map;
        return 'CANDIDATE_SAVED';
      }
      if (call.method == 'testSavedConcurrentPreview') {
        checked = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
          enabled: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Save preview candidate'),
      160,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Save preview candidate'));
    await tester.pumpAndSettle();
    expect(saved, {
      'cameraId': cameraId,
      'path': '/cam/realmonitor?channel=1&subtype=1',
    });
    await tester.scrollUntilVisible(
      find.text('Verify preview during recording'),
      120,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Verify preview during recording'));
    await tester.pumpAndSettle();
    expect(checked, {'cameraId': cameraId});
  });

  testWidgets('preview verification refresh keeps an unsaved path private', (
    tester,
  ) async {
    var state = 'CANDIDATE';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getSavedPreviewPath') {
        return {'saved': true, 'state': state};
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: '123e4567-e89b-12d3-a456-426614174000',
          cameraName: 'Imou Ranger 2',
          enabled: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    final field = find.widgetWithText(TextField, 'Separate RTSP preview path');
    await tester.scrollUntilVisible(
      field,
      160,
      scrollable: find.byType(Scrollable).first,
    );
    expect(tester.widget<TextField>(field).controller?.text, isEmpty);
    await tester.enterText(field, '/custom/preview');
    state = 'VERIFIED_CONCURRENT';
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(field).controller?.text, '/custom/preview');
    expect(
      find.text('Separate preview verified with recording.'),
      findsOneWidget,
    );
  });

  testWidgets('recording policy saves selected camera and segment target', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? saved;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getRecordingPolicy') {
        return {
          'segmentSeconds': 30,
          'quotaBytes': 1073741824,
          'availableBytes': 7516192768,
          'recommendedReserveBytes': 2147483648,
          'retentionDays': null,
        };
      }
      if (call.method == 'setRecordingPolicy') {
        saved = call.arguments as Map;
        return 'SAVED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraRecordingSettingsScreen(
          cameraId: cameraId,
          cameraName: 'Imou Ranger 2',
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('30 seconds'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('60 seconds').last);
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Images'));
    await tester.tap(find.text('Images'));
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Scheduled image interval'));
    await tester.tap(
      find.descendant(
        of: find.byType(DropdownButton<int>).at(1),
        matching: find.text('Off'),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Every 10 seconds').last);
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Save recording settings'));
    await tester.tap(find.text('Save recording settings'));
    await tester.pumpAndSettle();
    expect(saved, {
      'cameraId': cameraId,
      'segmentSeconds': 60,
      'quotaBytes': 1073741824,
      'retentionDays': 0,
      'mode': 'CONTINUOUS',
      'snapshotIntervalSeconds': 10,
      'videoEnabled': true,
      'imageEnabled': true,
    });
    await tester.tap(find.text('Off').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('1 day').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Save recording settings'));
    await tester.pumpAndSettle();
    expect(find.text('Enable shorter age retention?'), findsOneWidget);
    await tester.tap(find.text('Enable age retention'));
    await tester.pumpAndSettle();
    expect(saved?['retentionDays'], 1);
    await tester.scrollUntilVisible(
      find.textContaining('Event-only recording is still unavailable'),
      -160,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      find.textContaining('Event-only recording is still unavailable'),
      findsOneWidget,
    );
    await tester.ensureVisible(find.text('Continuous capture'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Continuous capture'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Off').last);
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Save recording settings'),
      160,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Save recording settings'));
    await tester.pumpAndSettle();
    expect(saved?['mode'], 'OFF');
  });

  testWidgets('missing password after endpoint selection does not start', (
    tester,
  ) async {
    var recordingCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'startPhaseZero') recordingCalls++;
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera username'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera username'),
      'device-user',
    );
    tester.testTextInput.hide();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    expect(recordingCalls, 0);
    expect(
      find.text(
        'Enter the camera device password again. A-NVR clears it after each accepted test.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('long recording selection reaches native request', (
    tester,
  ) async {
    Map<dynamic, dynamic>? captured;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroEnvironment') return null;
      if (call.method == 'getPhaseZeroState') return 'QUEUED';
      if (call.method == 'startPhaseZero') {
        captured = call.arguments as Map;
        return 'QUEUED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Recording test length'),
      250,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('30 seconds'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('1 hour').last);
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Start 1-hour test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start 1-hour test'));
    await tester.pumpAndSettle();
    expect(captured?['durationSeconds'], 3600);
    expect(find.text('Start 1-hour test'), findsOneWidget);
  });

  testWidgets('live view is explicit and never starts recording', (
    tester,
  ) async {
    Map<dynamic, dynamic>? liveRequest;
    var recordingCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'startPhaseZero') recordingCalls++;
      if (call.method == 'startPhaseZeroLive') {
        liveRequest = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      '192.168.1.2',
    );
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera password'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera password'),
      'private-preview-test-value',
    );
    tester.testTextInput.hide();
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Test 60-second live view'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Test 60-second live view'));
    await tester.pumpAndSettle();
    expect(recordingCalls, 0);
    expect(liveRequest?['host'], '192.168.1.2');
    expect(liveRequest?['password'], 'private-preview-test-value');
    expect(liveRequest?['routeMode'], 'WIFI_LAN');
    expect(liveRequest?['concurrentTest'], false);
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera password'),
      -180,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      tester
          .widget<TextField>(find.widgetWithText(TextField, 'Camera password'))
          .controller
          ?.text,
      isEmpty,
    );
  });

  testWidgets('capacity preview requires an explicit active-recording action', (
    tester,
  ) async {
    Map<dynamic, dynamic>? liveRequest;
    var recordingCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'RUNNING_UNVERIFIED';
      if (call.method == 'startPhaseZero') recordingCalls++;
      if (call.method == 'startPhaseZeroLive') {
        liveRequest = call.arguments as Map;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera password'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.enterText(
      find.widgetWithText(TextField, 'Camera password'),
      'capacity-test-value',
    );
    tester.testTextInput.hide();
    await tester.scrollUntilVisible(
      find.text('Test substream live view during recording'),
      250,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Test substream live view during recording'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Test substream live view during recording'));
    await tester.pumpAndSettle();
    expect(recordingCalls, 0);
    expect(liveRequest?['concurrentTest'], true);
    expect(liveRequest?['path'], '/cam/realmonitor?channel=1&subtype=1');
    expect(liveRequest?['password'], 'capacity-test-value');
  });

  testWidgets('Phase 0 offers only the existing Wi-Fi LAN route', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Existing Wi-Fi LAN'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Existing Wi-Fi LAN'), findsOneWidget);
    expect(find.text('Phone hotspot (manual setup)'), findsNothing);
  });

  testWidgets('start error is shown beside the button', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'startPhaseZero') {
        throw PlatformException(code: 'INVALID_INPUT');
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Check the camera address, RTSP port, and path, then try again.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('sanitized native open failure is shown after refresh', (
    tester,
  ) async {
    var state = 'QUEUED';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return state;
      if (call.method == 'startPhaseZero') return 'QUEUED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    state = 'RTSP_OPEN_FAILED';
    await tester.tap(find.text('Refresh test result'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Could not open the RTSP stream. Check the selected camera, path, and camera device login.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('short native capture is never shown as a completed clip', (
    tester,
  ) async {
    var state = 'RUNNING_UNVERIFIED';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return state;
      if (call.method == 'startPhaseZero') return 'QUEUED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    state = 'SHORT_CAPTURE';
    await tester.tap(find.text('Refresh test result'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'The stream ended before the selected test had enough video. The partial file remains unverified.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('container check does not claim playback or healthy recording', (
    tester,
  ) async {
    var state = 'RUNNING_UNVERIFIED';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return state;
      if (call.method == 'startPhaseZero') return 'QUEUED';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Start 30-second test'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Start 30-second test'));
    await tester.pumpAndSettle();
    state = 'CONTAINER_METADATA_OK';
    await tester.tap(find.text('Refresh test result'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Container metadata passed on this phone. The private clip still needs playback validation.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('existing private clip check reports metadata only', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'probeExistingPhaseZeroClip') {
        return 'CONTAINER_METADATA_OK';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Check newest private clip'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(find.text('Check newest private clip'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Check newest private clip'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Newest private clip metadata passed on this phone. Playback remains unverified.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('on-phone decode result keeps visual playback unverified', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'decodeNewestPhaseZeroClip') return 'DECODE_OK';
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Decode newest private clip on phone'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Decode newest private clip on phone'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'Newest private clip decoded on this phone with at least 25 seconds of video. Visual playback and seeking remain unverified.',
      ),
      findsOneWidget,
    );
  });

  testWidgets('private playback opens only through native user action', (
    tester,
  ) async {
    var opened = false;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'playNewestPhaseZeroClip') {
        opened = true;
        return 'OPENED';
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    expect(opened, isFalse);
    await tester.scrollUntilVisible(
      find.text('Play metadata-verified test clip on phone'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Play metadata-verified test clip on phone'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Play metadata-verified test clip on phone'));
    await tester.pumpAndSettle();
    expect(opened, isTrue);
  });

  testWidgets('failed or missing latest clip is not presented as playable', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'SHORT_CAPTURE';
      if (call.method == 'playNewestPhaseZeroClip') {
        throw PlatformException(code: 'NO_PENDING_CLIP');
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Play metadata-verified test clip on phone'),
      300,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.ensureVisible(
      find.text('Play metadata-verified test clip on phone'),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Play metadata-verified test clip on phone'));
    await tester.pumpAndSettle();
    expect(
      find.text(
        'No metadata-verified test clip is available for the latest result.',
      ),
      findsOneWidget,
    );
  });

  testWidgets(
    'detected candidate fills endpoint but leaves credentials blank',
    (tester) async {
      messenger.setMockMethodCallHandler(channel, (call) async {
        if (call.method == 'getPhaseZeroState') return 'IDLE';
        if (call.method == 'discoverImouCandidates') {
          return <Map<String, Object?>>[
            {'host': '192.168.1.25', 'port': 8554, 'source': 'TCP_PORT'},
          ];
        }
        return null;
      });
      await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
      await tester.pumpAndSettle();
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'Camera username'),
        180,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Camera username'),
        'previous-user',
      );
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'Camera password'),
        180,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Camera password'),
        'previous-password',
      );
      tester.testTextInput.hide();
      await tester.pumpAndSettle();
      await tester.scrollUntilVisible(
        find.text('Find local camera endpoints'),
        -180,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.ensureVisible(find.text('Find local camera endpoints'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Find local camera endpoints'));
      await tester.pumpAndSettle();
      expect(find.textContaining('Found 1 possible endpoint.'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.text('Camera endpoint 1'),
        180,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.tap(find.text('Camera endpoint 1'));
      await tester.pumpAndSettle();
      expect(find.text('Camera endpoint 1'), findsOneWidget);
      expect(
        find.text(
          '192.168.1.25:8554 · Open TCP port only; identity unverified',
        ),
        findsOneWidget,
      );
      await tester.scrollUntilVisible(
        find.text('Found 1 possible endpoint.'),
        -100,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Found 1 possible endpoint.'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
        180,
        scrollable: find.byType(Scrollable).first,
      );
      final hostField = tester.widget<TextField>(
        find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      );
      expect(hostField.controller?.text, '192.168.1.25');
      final portField = tester.widget<TextField>(
        find.widgetWithText(TextField, 'RTSP port'),
      );
      expect(portField.controller?.text, '8554');
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'RTSP path, beginning with /'),
        180,
        scrollable: find.byType(Scrollable).first,
      );
      final pathField = tester.widget<TextField>(
        find.widgetWithText(TextField, 'RTSP path, beginning with /'),
      );
      expect(
        pathField.controller?.text,
        '/cam/realmonitor?channel=1&subtype=0',
      );
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'Camera username'),
        -120,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.pumpAndSettle();
      final userField = tester.widget<TextField>(
        find.widgetWithText(TextField, 'Camera username'),
      );
      expect(userField.controller?.text, isEmpty);
      await tester.scrollUntilVisible(
        find.widgetWithText(TextField, 'Camera password'),
        120,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.pumpAndSettle();
      final passwordField = tester.widget<TextField>(
        find.widgetWithText(TextField, 'Camera password'),
      );
      expect(passwordField.controller?.text, isEmpty);
    },
  );

  testWidgets('two detected endpoints remain visible after choosing one', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'discoverImouCandidates') {
        return <Map<String, Object?>>[
          {'host': '192.168.1.25', 'port': 554, 'source': 'ONVIF_REPLY'},
          {'host': '192.168.1.26', 'port': 8554, 'source': 'RTSP_SERVICE'},
        ];
      }
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Find local camera endpoints'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Found 2 possible endpoints.'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Camera endpoint 2'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      find.text(
        '192.168.1.26:8554 · RTSP service advertisement; identity unverified',
      ),
      findsOneWidget,
    );
    await tester.tap(find.text('Camera endpoint 2'));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Camera endpoint 1'),
      -100,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Camera endpoint 1'), findsOneWidget);
    expect(
      find.text(
        '192.168.1.25:554 · ONVIF reply; RTSP port proposed; identity unverified',
      ),
      findsOneWidget,
    );
    await tester.scrollUntilVisible(
      find.text('Camera endpoint 2'),
      100,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Camera endpoint 2'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Found 2 possible endpoints.'),
      -180,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Found 2 possible endpoints.'), findsOneWidget);
  });

  testWidgets('empty local probe leaves camera address unfilled', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getPhaseZeroState') return 'IDLE';
      if (call.method == 'discoverImouCandidates') return <Object>[];
      return null;
    });
    await tester.pumpWidget(const MaterialApp(home: FeasibilityScreen()));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Find local camera endpoints'));
    await tester.pumpAndSettle();
    expect(
      find.textContaining('No camera endpoint found on local RTSP ports'),
      findsOneWidget,
    );
    await tester.scrollUntilVisible(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    final field = tester.widget<TextField>(
      find.widgetWithText(TextField, 'Camera LAN IPv4 address'),
    );
    expect(field.controller?.text, isEmpty);
  });

  testWidgets('Camera List choice creates no live decoder', (tester) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? started;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {
            'cameraId': cameraId,
            'name': 'Imou Ranger 2',
            'enabled': true,
            'mode': 'CONTINUOUS',
            'videoEnabled': true,
            'imageEnabled': false,
          },
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {
          'state': 'STOPPED',
          'active': false,
          'readySegments': 2,
          'reconnectGaps': 1,
        };
      }
      if (call.method == 'startContinuousRecording') {
        started = call.arguments as Map;
        return 'START_ACCEPTED';
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.text('Imou Ranger 2'), findsOneWidget);
    expect(find.text('Your cameras'), findsOneWidget);
    expect(find.text('Recorder: STOPPED'), findsOneWidget);
    expect(find.text('2 verified video clips'), findsOneWidget);
    expect(find.text('1 reconnect gap in latest session'), findsOneWidget);
    expect(find.byType(AndroidView), findsNothing);
    await tester.tap(find.text('Start'));
    await tester.pumpAndSettle();
    expect(started, {'cameraId': cameraId});
  });

  testWidgets('Home defaults to visible Live Grid and List stays selectable', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    String? layout;
    var recorderCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return layout;
      if (call.method == 'setHomeLayout') {
        layout = (call.arguments as Map)['layout'] as String;
        return layout;
      }
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'STOPPED', 'active': false};
      }
      if (call.method == 'startContinuousRecording' ||
          call.method == 'stopContinuousRecording') {
        recorderCalls++;
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<SegmentedButton<String>>(find.byType(SegmentedButton<String>))
          .selected,
      {'HOME_GRID'},
    );
    expect(find.byType(AndroidView), findsOneWidget);
    await tester.tap(find.text('Camera List'));
    await tester.pumpAndSettle();
    expect(layout, 'HOME_LIST');
    expect(find.byType(AndroidView), findsNothing);
    expect(find.text('Your cameras'), findsOneWidget);
    expect(recorderCalls, 0);
  });

  testWidgets(
    'archived camera is excluded from live grid but keeps its library',
    (tester) async {
      const cameraId = '123e4567-e89b-12d3-a456-426614174000';
      var recorderCalls = 0;
      messenger.setMockMethodCallHandler(channel, (call) async {
        if (call.method == 'getHomeLayout') return 'HOME_LIST';
        if (call.method == 'listSavedCameras') {
          return <Map<String, Object?>>[
            {
              'cameraId': cameraId,
              'name': 'Archived fixture',
              'enabled': false,
              'archived': true,
            },
          ];
        }
        if (call.method == 'startContinuousRecording' ||
            call.method == 'stopContinuousRecording') {
          recorderCalls++;
        }
        return null;
      });
      await tester.pumpWidget(const ANvrApp());
      await tester.pumpAndSettle();
      expect(find.text('Archived · media retained'), findsOneWidget);
      expect(find.text('Recordings'), findsWidgets);
      expect(find.text('Images'), findsWidgets);
      expect(find.text('Live'), findsNothing);
      expect(find.text('Start'), findsNothing);
      expect(find.text('Setup'), findsNothing);
      expect(find.byType(AndroidView), findsNothing);
      await tester.tap(find.text('Live Grid'));
      await tester.pumpAndSettle();
      expect(find.byType(AndroidView), findsNothing);
      expect(find.textContaining('No active cameras'), findsOneWidget);
      expect(recorderCalls, 0);
    },
  );

  testWidgets('camera archive requires confirmation and immutable camera ID', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? archived;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'archiveSavedCamera') {
        archived = call.arguments as Map;
        return 'ARCHIVED';
      }
      return null;
    });
    await tester.pumpWidget(
      const MaterialApp(
        home: CameraSetupScreen(
          cameraId: cameraId,
          cameraName: 'Fixture',
          enabled: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
      find.text('Remove camera setup, keep media'),
      180,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(find.text('Remove camera setup, keep media'));
    await tester.pumpAndSettle();
    expect(find.textContaining('original ID'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(archived, isNull);
    await tester.tap(find.text('Remove camera setup, keep media'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Remove setup, keep media'));
    await tester.pumpAndSettle();
    expect(archived, {'cameraId': cameraId, 'confirmed': true});
  });

  testWidgets('archived media cleanup is confirmed and camera scoped', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? cleanup;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {
            'cameraId': cameraId,
            'name': 'Archived fixture',
            'enabled': false,
            'archived': true,
          },
        ];
      }
      if (call.method == 'deleteArchivedCameraEligibleMedia') {
        cleanup = call.arguments as Map;
        return {'operationId': '123e4567-e89b-12d3-a456-426614174001'};
      }
      if (call.method == 'getArchivedMediaCleanupStatus') {
        expect(call.arguments, {
          'cameraId': cameraId,
          'operationId': '123e4567-e89b-12d3-a456-426614174001',
        });
        return {
          'state': 'BLOCKED',
          'deletedVideo': 1,
          'deletedImages': 1,
          'remainingVideo': 2,
          'remainingImages': 0,
          'remainingFiles': 3,
          'unknownFiles': 1,
        };
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete eligible media'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Pinned, in-use, incomplete'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(cleanup, isNull);
    await tester.tap(find.text('Delete eligible media'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete eligible media').last);
    await tester.pumpAndSettle();
    expect(cleanup, {'cameraId': cameraId, 'confirmed': true});
    expect(find.textContaining('2 video records'), findsOneWidget);
  });

  testWidgets('Home expands one live tile without touching the recorder', (
    tester,
  ) async {
    var recorderCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_GRID';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {
            'cameraId': '123e4567-e89b-12d3-a456-426614174000',
            'name': 'Camera A',
            'enabled': true,
          },
          {
            'cameraId': '123e4567-e89b-12d3-a456-426614174001',
            'name': 'Camera B',
            'enabled': true,
          },
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'STOPPED', 'active': false};
      }
      if (call.method == 'startContinuousRecording' ||
          call.method == 'stopContinuousRecording') {
        recorderCalls++;
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.byType(AndroidView), findsNWidgets(2));
    await tester.tap(find.byTooltip('Expand Camera A live tile'));
    await tester.pumpAndSettle();
    expect(find.byType(AndroidView), findsOneWidget);
    expect(find.text('Camera B'), findsNothing);
    await tester.tap(find.byTooltip('Show all cameras'));
    await tester.pumpAndSettle();
    expect(find.byType(AndroidView), findsNWidgets(2));
    expect(recorderCalls, 0);
  });

  testWidgets('A-NVR follows device brightness with accessible status text', (
    tester,
  ) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') return <Object>[];
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    final app = tester.widget<MaterialApp>(find.byType(MaterialApp));
    expect(app.themeMode, ThemeMode.system);
    expect(app.theme?.brightness, Brightness.light);
    expect(app.darkTheme?.brightness, Brightness.dark);
    expect(
      find.text('No saved cameras. Add a camera to begin.'),
      findsOneWidget,
    );
  });

  testWidgets('appearance choice is saved and restored without recording', (
    tester,
  ) async {
    var saved = 'SYSTEM';
    var recorderCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getThemeMode') return saved;
      if (call.method == 'setThemeMode') {
        saved = (call.arguments as Map)['mode'] as String;
        return saved;
      }
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') return <Object>[];
      if (call.method == 'startContinuousRecording' ||
          call.method == 'stopContinuousRecording') {
        recorderCalls++;
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Settings').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Dark'));
    await tester.pumpAndSettle();
    expect(saved, 'DARK');
    expect(
      tester.widget<MaterialApp>(find.byType(MaterialApp)).themeMode,
      ThemeMode.dark,
    );
    expect(recorderCalls, 0);
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(
      tester.widget<MaterialApp>(find.byType(MaterialApp)).themeMode,
      ThemeMode.dark,
    );
  });

  testWidgets('Home hides stale recorder state while a refresh is pending', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    final pending = Completer<Map<String, Object?>>();
    var statusCalls = 0;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        statusCalls++;
        if (statusCalls == 1) {
          return {'state': 'STOPPED', 'active': false, 'readySegments': 2};
        }
        return pending.future;
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.text('Recorder: STOPPED'), findsOneWidget);
    await tester.tap(find.byTooltip('Refresh cameras'));
    await tester.pump();
    expect(find.text('Recorder: Loading'), findsOneWidget);
    expect(find.text('2 verified video clips'), findsNothing);
    expect(
      tester
          .widget<TextButton>(find.widgetWithText(TextButton, 'Start'))
          .onPressed,
      isNull,
    );
    pending.complete({
      'state': 'RECORDING',
      'active': true,
      'readySegments': 3,
    });
    await tester.pumpAndSettle();
    expect(find.text('Recorder: RECORDING'), findsOneWidget);
    expect(find.text('3 verified video clips'), findsOneWidget);
  });

  testWidgets('Home does not admit preview or Start after status failure', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        throw PlatformException(code: 'STORAGE_ERROR');
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.text('Recorder: UNAVAILABLE'), findsOneWidget);
    expect(
      tester
          .widget<TextButton>(find.widgetWithText(TextButton, 'Start'))
          .onPressed,
      isNull,
    );
    expect(find.byType(AndroidView), findsNothing);
  });

  testWidgets('Home layout selection is saved and restored', (tester) async {
    var layout = 'HOME_GRID';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return layout;
      if (call.method == 'setHomeLayout') {
        layout = (call.arguments as Map)['layout'] as String;
        return layout;
      }
      if (call.method == 'listSavedCameras') return <Object>[];
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Camera List'));
    await tester.pumpAndSettle();
    expect(layout, 'HOME_LIST');
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<SegmentedButton<String>>(find.byType(SegmentedButton<String>))
          .selected,
      {'HOME_LIST'},
    );
  });

  testWidgets('late startup layout read cannot replace a new List choice', (
    tester,
  ) async {
    final oldRead = Completer<String>();
    String? saved;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return oldRead.future;
      if (call.method == 'setHomeLayout') {
        saved = (call.arguments as Map)['layout'] as String;
        return saved;
      }
      if (call.method == 'listSavedCameras') return <Object>[];
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pump();
    await tester.tap(find.text('Camera List'));
    await tester.pumpAndSettle();
    expect(saved, 'HOME_LIST');
    oldRead.complete('HOME_GRID');
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<SegmentedButton<String>>(find.byType(SegmentedButton<String>))
          .selected,
      {'HOME_LIST'},
    );
  });

  testWidgets('Home grid pauses previews while the recorder is active', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_GRID';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'RECORDING', 'active': true, 'readySegments': 1};
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.text('Preview paused for recording'), findsOneWidget);
    expect(find.byType(AndroidView), findsNothing);
  });

  testWidgets('verified separate preview stays visible during recording', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_GRID';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {
          'state': 'WRITING_UNVERIFIED',
          'active': true,
          'concurrentPreviewVerified': true,
        };
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    expect(find.byType(AndroidView), findsOneWidget);
    expect(find.text('Preview paused for recording'), findsNothing);
  });

  testWidgets('media tabs choose a camera before querying its library', (
    tester,
  ) async {
    const cameraId = '123e4567-e89b-12d3-a456-426614174000';
    Map<dynamic, dynamic>? videoRequest;
    Map<dynamic, dynamic>? imageRequest;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getHomeLayout') return 'HOME_LIST';
      if (call.method == 'listSavedCameras') {
        return <Map<String, Object?>>[
          {'cameraId': cameraId, 'name': 'Imou Ranger 2', 'enabled': true},
        ];
      }
      if (call.method == 'getContinuousStatus') {
        return {'state': 'STOPPED', 'active': false, 'readySegments': 1};
      }
      if (call.method == 'listCameraSegments') {
        videoRequest = call.arguments as Map;
        return <Object>[];
      }
      if (call.method == 'listCameraSnapshots') {
        imageRequest = call.arguments as Map;
        return <Object>[];
      }
      return null;
    });
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();
    await tester.tap(find.byIcon(Icons.movie_outlined));
    await tester.pumpAndSettle();
    expect(videoRequest, isNull);
    await tester.tap(find.text('Imou Ranger 2'));
    await tester.pumpAndSettle();
    expect(videoRequest?['cameraId'], cameraId);
    await tester.tap(find.byTooltip('Choose another camera'));
    await tester.pumpAndSettle();
    await tester.tap(find.byIcon(Icons.image_outlined));
    await tester.pumpAndSettle();
    expect(imageRequest, isNull);
    await tester.tap(find.text('Imou Ranger 2'));
    await tester.pumpAndSettle();
    expect(imageRequest?['cameraId'], cameraId);
    await tester.tap(find.byTooltip('Choose another camera'));
    await tester.pumpAndSettle();
    expect(find.text('Imou Ranger 2'), findsOneWidget);
  });
}
