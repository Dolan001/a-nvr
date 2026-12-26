import 'package:a_nvr/main.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel('a_nvr/phase0');

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, null);
  });

  testWidgets('shows truthful recording state and Android API', (tester) async {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, (call) async {
          expect(call.method, 'getPhaseZeroEnvironment');
          return <String, Object?>{'androidApi': 36, 'ffmpegLoaded': true};
        });

    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();

    expect(find.text('A-NVR'), findsOneWidget);
    expect(find.text('Recording unavailable'), findsOneWidget);
    expect(find.text('Android API 36'), findsOneWidget);
    expect(find.text('Native FFmpeg libraries loaded'), findsOneWidget);
  });

  testWidgets('does not claim device information without a native bridge', (
    tester,
  ) async {
    await tester.pumpWidget(const ANvrApp());
    await tester.pumpAndSettle();

    expect(find.text('Android device information unavailable'), findsOneWidget);
    expect(find.text('Native FFmpeg libraries unavailable'), findsOneWidget);
    expect(find.text('Recording unavailable'), findsOneWidget);
  });
}
