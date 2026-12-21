import 'package:echobox_gift_store/main.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:url_launcher_platform_interface/link.dart';
import 'package:url_launcher_platform_interface/url_launcher_platform_interface.dart';

const MethodChannel _deepLinkChannel = MethodChannel(
  'echobox/gift_store_deep_links',
);

/// Records calls made through url_launcher without touching the platform.
class FakeUrlLauncherPlatform extends UrlLauncherPlatform {
  final List<String> launchedUrls = <String>[];
  final List<LaunchOptions> launchOptions = <LaunchOptions>[];
  bool result = true;

  @override
  LinkDelegate? get linkDelegate => null;

  @override
  Future<bool> launchUrl(String url, LaunchOptions options) async {
    launchedUrls.add(url);
    launchOptions.add(options);
    return result;
  }
}

FakeUrlLauncherPlatform installFakeLauncher() {
  final fake = FakeUrlLauncherPlatform();
  final original = UrlLauncherPlatform.instance;
  UrlLauncherPlatform.instance = fake;
  addTearDown(() => UrlLauncherPlatform.instance = original);
  return fake;
}

void useTallSurface(WidgetTester tester) {
  tester.view.physicalSize = const Size(1080, 2400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
}

void mockInitialDeepLink(String? link) {
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(_deepLinkChannel, (call) async {
    if (call.method == 'getInitialLink') return link;
    return null;
  });
  addTearDown(() => messenger.setMockMethodCallHandler(_deepLinkChannel, null));
}

Future<void> sendNativeDeepLink(String link) async {
  await TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
      .handlePlatformMessage(
    _deepLinkChannel.name,
    const StandardMethodCodec().encodeMethodCall(
      MethodCall('onDeepLink', link),
    ),
    (_) {},
  );
}

void main() {
  test('buildEchoBoxGiftUri carries the selected gift name and code', () {
    final uri = buildEchoBoxGiftUri(
      giftName: 'Cute Teddy Bear',
      giftCode: 'GIFT-845',
    );

    expect(uri.scheme, 'echobox');
    expect(uri.host, 'gift');
    expect(uri.queryParameters['name'], 'Cute Teddy Bear');
    expect(uri.queryParameters['code'], 'GIFT-845');
  });

  test('buildEchoBoxGiftUri encodes special characters safely', () {
    final uri = buildEchoBoxGiftUri(
      giftName: 'Coffee & Cake',
      giftCode: 'GIFT-100',
    );

    expect(uri.queryParameters['name'], 'Coffee & Cake');
    expect(uri.queryParameters['code'], 'GIFT-100');
  });

  test('isGiftStoreDeepLink recognizes supported deep link forms', () {
    expect(isGiftStoreDeepLink(Uri.parse('echogift://browse')), isTrue);
    expect(isGiftStoreDeepLink(Uri.parse('ECHOGIFT://BROWSE')), isTrue);
    expect(isGiftStoreDeepLink(Uri.parse('/browse')), isTrue);
    expect(
      isGiftStoreDeepLink(Uri.parse('https://example.com/browse')),
      isFalse,
    );
    expect(isGiftStoreDeepLink(Uri.parse('echogift://other')), isFalse);
    expect(
      isGiftStoreDeepLink(Uri.parse('echobox://gift?name=A&code=B')),
      isFalse,
    );
  });

  testWidgets('shows the gift store and opens gift details', (tester) async {
    useTallSurface(tester);
    await tester.pumpWidget(const GiftStoreApp());

    expect(find.text('EchoBox Gifts'), findsOneWidget);
    expect(find.text('Birthday Cake'), findsOneWidget);

    await tester.tap(find.text('Birthday Cake'));
    await tester.pumpAndSettle();

    expect(find.text('Gift Details'), findsOneWidget);
    expect(find.text('Attach Gift to EchoBox'), findsOneWidget);
  });

  testWidgets('echogift://browse route on cold start lands on the gift store', (
    tester,
  ) async {
    tester.binding.platformDispatcher.defaultRouteNameTestValue =
        'echogift://browse';
    addTearDown(
      tester.binding.platformDispatcher.clearDefaultRouteNameTestValue,
    );

    await tester.pumpWidget(const GiftStoreApp());
    await tester.pumpAndSettle();

    expect(find.text('EchoBox Gifts'), findsOneWidget);
    final navigator = tester.state<NavigatorState>(find.byType(Navigator));
    expect(navigator.canPop(), isFalse);
  });

  testWidgets(
    'initial echogift://browse delivered by the host opens the store',
    (tester) async {
      useTallSurface(tester);
      mockInitialDeepLink('echogift://browse');

      await tester.pumpWidget(const GiftStoreApp());
      await tester.pumpAndSettle();

      expect(find.text('EchoBox Gifts'), findsOneWidget);
      final navigator = tester.state<NavigatorState>(find.byType(Navigator));
      expect(navigator.canPop(), isFalse);
    },
  );

  testWidgets('echogift://browse while already running returns to the store', (
    tester,
  ) async {
    useTallSurface(tester);
    await tester.pumpWidget(const GiftStoreApp());
    await tester.tap(find.text('Birthday Cake'));
    await tester.pumpAndSettle();
    expect(find.text('Gift Details'), findsOneWidget);

    await sendNativeDeepLink('echogift://browse');
    await tester.pumpAndSettle();

    expect(find.text('EchoBox Gifts'), findsOneWidget);
    expect(find.text('Gift Details'), findsNothing);
  });

  testWidgets('unrelated links do not navigate away from gift details', (
    tester,
  ) async {
    useTallSurface(tester);
    await tester.pumpWidget(const GiftStoreApp());
    await tester.tap(find.text('Birthday Cake'));
    await tester.pumpAndSettle();

    await sendNativeDeepLink('echobox://gift?name=Coffee&code=GIFT-845');
    await tester.pumpAndSettle();

    expect(find.text('Gift Details'), findsOneWidget);
  });

  testWidgets(
    'Attach Gift to EchoBox launches echobox://gift with dynamic name and code',
    (tester) async {
      useTallSurface(tester);
      final fakeLauncher = installFakeLauncher();

      await tester.pumpWidget(const GiftStoreApp());
      await tester.tap(find.text('Cute Teddy Bear'));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Attach Gift to EchoBox'));
      await tester.pumpAndSettle();

      expect(fakeLauncher.launchedUrls, hasLength(1));
      expect(
        fakeLauncher.launchOptions.single.mode,
        PreferredLaunchMode.externalApplication,
      );

      final launchedUri = Uri.parse(fakeLauncher.launchedUrls.single);
      expect(launchedUri.scheme, 'echobox');
      expect(launchedUri.host, 'gift');
      expect(launchedUri.queryParameters['name'], 'Cute Teddy Bear');
      expect(
        launchedUri.queryParameters['code'],
        matches(RegExp(r'^GIFT-\d{3}$')),
      );
      expect(find.text('Gift attached!'), findsOneWidget);
    },
  );

  testWidgets('each attach generates the code for the selected gift', (
    tester,
  ) async {
    useTallSurface(tester);
    final fakeLauncher = installFakeLauncher();

    await tester.pumpWidget(const GiftStoreApp());

    for (final giftName in ['Rose Bouquet', 'Golden Star']) {
      await tester.tap(find.text(giftName));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Attach Gift to EchoBox'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Done'));
      await tester.pumpAndSettle();
    }

    expect(fakeLauncher.launchedUrls, hasLength(2));
    final first = Uri.parse(fakeLauncher.launchedUrls[0]);
    final second = Uri.parse(fakeLauncher.launchedUrls[1]);
    expect(first.queryParameters['name'], 'Rose Bouquet');
    expect(second.queryParameters['name'], 'Golden Star');
    expect(first.queryParameters['code'], matches(RegExp(r'^GIFT-\d{3}$')));
    expect(second.queryParameters['code'], matches(RegExp(r'^GIFT-\d{3}$')));
  });

  testWidgets('Attach Gift to EchoBox handles EchoBox not being installed', (
    tester,
  ) async {
    useTallSurface(tester);
    final fakeLauncher = installFakeLauncher()..result = false;

    await tester.pumpWidget(const GiftStoreApp());
    await tester.tap(find.text('Birthday Cake'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Attach Gift to EchoBox'));
    await tester.pumpAndSettle();

    expect(fakeLauncher.launchedUrls, hasLength(1));
    expect(find.textContaining('Could not open EchoBox'), findsOneWidget);
    expect(find.text('Gift attached!'), findsNothing);
  });
}
