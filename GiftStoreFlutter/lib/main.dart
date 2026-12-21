import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

const MethodChannel _deepLinkChannel = MethodChannel(
  'echobox/gift_store_deep_links',
);

const String giftStoreScheme = 'echogift';
const String giftStoreHost = 'browse';
const String echoBoxScheme = 'echobox';
const String echoBoxGiftHost = 'gift';

/// Deep link that opens EchoGift on its Gift Store screen.
Uri buildGiftStoreUri() => Uri(scheme: giftStoreScheme, host: giftStoreHost);

/// Deep link that hands the selected gift over to EchoBox.
/// The gift name and code are always taken from the current selection/code.
Uri buildEchoBoxGiftUri({required String giftName, required String giftCode}) {
  return Uri(
    scheme: echoBoxScheme,
    host: echoBoxGiftHost,
    queryParameters: <String, String>{'name': giftName, 'code': giftCode},
  );
}

/// Returns true when [uri] targets the Gift Store screen.
/// Flutter's Navigator 1.0 can hand us either the full `echogift://browse`
/// URI or only its `/browse` path, so both forms are accepted.
bool isGiftStoreDeepLink(Uri uri) {
  if (uri.scheme.toLowerCase() == giftStoreScheme &&
      uri.host.toLowerCase() == giftStoreHost) {
    return true;
  }
  final path = uri.path.toLowerCase();
  return (uri.scheme.isEmpty || uri.scheme.toLowerCase() == 'flutter') &&
      (path == '/browse' || path == 'browse');
}

bool _isGiftStoreRouteName(String? routeName) {
  if (routeName == null) return false;
  final trimmed = routeName.trim();
  if (trimmed.isEmpty) return false;
  final uri = Uri.tryParse(trimmed);
  return uri != null && isGiftStoreDeepLink(uri);
}

/// Launches EchoBox through url_launcher. Returns false when EchoBox is not
/// installed or cannot be opened instead of throwing.
Future<bool> launchEchoBoxGift(Uri uri) async {
  try {
    return await launchUrl(uri, mode: LaunchMode.externalApplication);
  } catch (_) {
    return false;
  }
}

void main() {
  runApp(const GiftStoreApp());
}

class Gift {
  final String name;
  final int price;
  final String icon;
  final String description;
  final String details;

  const Gift({
    required this.name,
    required this.price,
    required this.icon,
    required this.description,
    required this.details,
  });
}

const sampleGifts = <Gift>[
  Gift(
    name: 'Birthday Cake',
    price: 250,
    icon: '🎂',
    description: 'A sweet surprise for a special day.',
    details:
        'Celebrate a special memory with a delicious virtual birthday cake. A thoughtful gift for birthdays and happy milestones.',
  ),
  Gift(
    name: 'Rose Bouquet',
    price: 180,
    icon: '💐',
    description: 'Send love with a beautiful bouquet.',
    details:
        'A classic bouquet of roses to express love, appreciation, and gratitude to someone important.',
  ),
  Gift(
    name: 'Cute Teddy Bear',
    price: 320,
    icon: '🧸',
    description: 'A soft friend to make someone smile.',
    details:
        'A cute teddy bear that represents comfort, warmth, and a little reminder that someone cares.',
  ),
  Gift(
    name: 'Gift Box',
    price: 200,
    icon: '🎁',
    description: 'A surprise wrapped with happiness.',
    details:
        'A beautifully wrapped mystery gift. Add a little excitement to a future memory with this surprise box.',
  ),
  Gift(
    name: 'Golden Star',
    price: 150,
    icon: '⭐',
    description: 'A little sparkle for a big achievement.',
    details:
        'Celebrate success, effort, and personal achievements with a shining golden star.',
  ),
  Gift(
    name: 'Chocolate Box',
    price: 220,
    icon: '🍫',
    description: 'A delicious way to say thank you.',
    details:
        'A box of sweet chocolates: a simple and cheerful way to brighten someone’s day.',
  ),
];

class GiftStoreApp extends StatefulWidget {
  const GiftStoreApp({super.key});

  @override
  State<GiftStoreApp> createState() => _GiftStoreAppState();
}

class _GiftStoreAppState extends State<GiftStoreApp>
    with WidgetsBindingObserver {
  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey<NavigatorState>();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _deepLinkChannel.setMethodCallHandler(_handleNativeDeepLink);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _checkInitialDeepLink();
    });
  }

  @override
  void dispose() {
    _deepLinkChannel.setMethodCallHandler(null);
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  /// Called by the Android host activity when `echogift://browse` arrives
  /// while EchoGift is already running.
  Future<Object?> _handleNativeDeepLink(MethodCall call) async {
    if (call.method == 'onDeepLink' && call.arguments is String) {
      _handleIncomingLink(call.arguments as String);
    }
    return null;
  }

  /// Called once on startup to pick up a link that launched the app.
  Future<void> _checkInitialDeepLink() async {
    try {
      final link = await _deepLinkChannel.invokeMethod<String>(
        'getInitialLink',
      );
      _handleIncomingLink(link);
    } catch (_) {
      // No native host (e.g. widget tests or unsupported platforms).
    }
  }

  void _handleIncomingLink(String? rawLink) {
    if (rawLink == null || rawLink.isEmpty) return;
    final uri = Uri.tryParse(rawLink);
    if (uri == null || !isGiftStoreDeepLink(uri)) return;
    _openGiftStore();
  }

  /// Handles `echogift://browse` while EchoGift is already running.
  /// Returning true stops Flutter's default Navigator push so the existing
  /// Gift Store screen is brought to the front instead of stacking duplicates.
  @override
  Future<bool> didPushRouteInformation(
    RouteInformation routeInformation,
  ) async {
    if (isGiftStoreDeepLink(routeInformation.uri)) {
      _openGiftStore();
      return true;
    }
    return false;
  }

  void _openGiftStore() {
    final navigator = _navigatorKey.currentState;
    if (navigator != null) {
      navigator.popUntil((route) => route.isFirst);
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _navigatorKey.currentState?.popUntil((route) => route.isFirst);
    });
  }

  @override
  Widget build(BuildContext context) {
    const plum = Color(0xFF7652A3);
    return MaterialApp(
      navigatorKey: _navigatorKey,
      debugShowCheckedModeBanner: false,
      title: 'EchoBox Gift Store',
      theme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: plum,
          brightness: Brightness.light,
        ),
        scaffoldBackgroundColor: const Color(0xFFF8F6FB),
        appBarTheme: const AppBarTheme(
          backgroundColor: Color(0xFFF8F6FB),
          foregroundColor: Color(0xFF292333),
          elevation: 0,
          centerTitle: false,
        ),
      ),
      // The Gift Store list is the root screen. Whatever route the app is
      // launched with (including echogift://browse), start on it without
      // stacking a duplicate instance.
      onGenerateInitialRoutes: (String initialRoute) => <Route<dynamic>>[
        MaterialPageRoute<void>(
          settings: const RouteSettings(name: Navigator.defaultRouteName),
          builder: (_) => const GiftListScreen(),
        ),
      ],
      onGenerateRoute: (RouteSettings settings) {
        if (_isGiftStoreRouteName(settings.name)) {
          return MaterialPageRoute<void>(
            settings: settings,
            builder: (_) => const GiftListScreen(),
          );
        }
        return null;
      },
    );
  }
}

class GiftListScreen extends StatelessWidget {
  const GiftListScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'EchoBox Gifts',
          style: TextStyle(fontWeight: FontWeight.bold),
        ),
        actions: const [
          Padding(
            padding: EdgeInsets.only(right: 18),
            child: Icon(Icons.card_giftcard_rounded, color: Color(0xFF7652A3)),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(20, 8, 20, 24),
        children: [
          Container(
            padding: const EdgeInsets.all(22),
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                colors: [Color(0xFF7652A3), Color(0xFFA98ACB)],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(24),
            ),
            child: const Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('Make a memory sweeter ✨',
                    style: TextStyle(color: Colors.white70, fontSize: 13)),
                SizedBox(height: 8),
                Text(
                  'Send a little gift\nthrough time.',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 25,
                    height: 1.2,
                    fontWeight: FontWeight.bold,
                  ),
                ),
                SizedBox(height: 8),
                Text(
                  'Choose a gift to attach to your EchoBox.',
                  style: TextStyle(color: Colors.white, fontSize: 13),
                ),
              ],
            ),
          ),
          const SizedBox(height: 24),
          const Text(
            'Choose your gift',
            style: TextStyle(
              fontSize: 20,
              fontWeight: FontWeight.bold,
              color: Color(0xFF292333),
            ),
          ),
          const SizedBox(height: 12),
          ...sampleGifts.map(
            (gift) => Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: GiftCard(
                gift: gift,
                onTap: () {
                  Navigator.push(
                    context,
                    MaterialPageRoute(
                      builder: (_) => GiftDetailsScreen(gift: gift),
                    ),
                  );
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class GiftCard extends StatelessWidget {
  final Gift gift;
  final VoidCallback onTap;

  const GiftCard({super.key, required this.gift, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return Card(
      elevation: 0,
      color: Colors.white,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: const BorderSide(color: Color(0xFFECE6F2)),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            children: [
              Container(
                width: 62,
                height: 62,
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: const Color(0xFFF1EBF8),
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Text(gift.icon, style: const TextStyle(fontSize: 32)),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(gift.name,
                        style: const TextStyle(
                            fontWeight: FontWeight.bold, fontSize: 16)),
                    const SizedBox(height: 4),
                    Text(gift.description,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                            color: Color(0xFF77717F), fontSize: 12)),
                    const SizedBox(height: 7),
                    Text(
                      '${gift.price} EGP',
                      style: const TextStyle(
                        color: Color(0xFF7652A3),
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right_rounded, color: Color(0xFF968AA3)),
            ],
          ),
        ),
      ),
    );
  }
}

class GiftDetailsScreen extends StatelessWidget {
  final Gift gift;

  const GiftDetailsScreen({super.key, required this.gift});

  String createGiftCode() {
    final number = Random.secure().nextInt(900) + 100;
    return 'GIFT-$number';
  }

  Future<void> attachGift(BuildContext context) async {
    final giftCode = createGiftCode();
    final uri = buildEchoBoxGiftUri(giftName: gift.name, giftCode: giftCode);

    final launched = await launchEchoBoxGift(uri);
    if (!context.mounted) return;

    if (!launched) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Could not open EchoBox. Please make sure EchoBox is installed.',
          ),
        ),
      );
      return;
    }

    showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        icon: const Icon(Icons.check_circle_rounded,
            color: Color(0xFF7652A3), size: 42),
        title: const Text('Gift attached!'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text('${gift.name} is ready for your EchoBox.'),
            const SizedBox(height: 14),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: const Color(0xFFF1EBF8),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Column(
                children: [
                  const Text('YOUR GIFT CODE',
                      style: TextStyle(
                          color: Color(0xFF77717F),
                          fontSize: 11,
                          letterSpacing: 1.2)),
                  const SizedBox(height: 5),
                  Text(
                    giftCode,
                    style: const TextStyle(
                      color: Color(0xFF7652A3),
                      fontSize: 25,
                      fontWeight: FontWeight.bold,
                      letterSpacing: 2,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
        actions: [
          FilledButton(
            onPressed: () {
              Navigator.pop(dialogContext);
              Navigator.pop(context);
            },
            child: const Text('Done'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Gift Details')),
      body: Padding(
        padding: const EdgeInsets.all(22),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const SizedBox(height: 24),
            Container(
              height: 210,
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: const Color(0xFFF1EBF8),
                borderRadius: BorderRadius.circular(28),
              ),
              child: Text(gift.icon, style: const TextStyle(fontSize: 100)),
            ),
            const SizedBox(height: 26),
            Text(
              gift.name,
              style: const TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.bold,
                  color: Color(0xFF292333)),
            ),
            const SizedBox(height: 8),
            Text(
              '${gift.price} EGP',
              style: const TextStyle(
                color: Color(0xFF7652A3),
                fontSize: 20,
                fontWeight: FontWeight.bold,
              ),
            ),
            const SizedBox(height: 18),
            const Text('About this gift',
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold)),
            const SizedBox(height: 8),
            Text(
              gift.details,
              style: const TextStyle(
                  color: Color(0xFF77717F), height: 1.6, fontSize: 14),
            ),
            const Spacer(),
            FilledButton.icon(
              onPressed: () => attachGift(context),
              icon: const Icon(Icons.card_giftcard_rounded),
              label: const Text('Attach Gift to EchoBox'),
              style: FilledButton.styleFrom(
                backgroundColor: const Color(0xFF7652A3),
                foregroundColor: Colors.white,
                minimumSize: const Size.fromHeight(56),
                shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(16)),
                textStyle:
                    const TextStyle(fontSize: 15, fontWeight: FontWeight.bold),
              ),
            ),
            const SizedBox(height: 12),
          ],
        ),
      ),
    );
  }
}
