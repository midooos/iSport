import 'package:material_ui/material_ui.dart';

/// Palette et polices de frontend/src/index.css et PublicHome.css.
abstract final class AppColors {
  static const ink = Color(0xff0a342b);
  static const inkSoft = Color(0xff4e665d);
  static const court = Color(0xff145741);
  static const forest = Color(0xff0c4133);
  static const gold = Color(0xffffc642);
  static const chalk = Color(0xfffbf7f0);
  static const line = Color(0xffdce5dc);
  static const turfBg = Color(0xffe4f2e7);
  static const turf = Color(0xff176345);
  static const ember = Color(0xffa94332);
  static const emberBg = Color(0xfff9e7e1);
}

TextStyle heading(double size, {Color color = AppColors.ink}) => TextStyle(
  fontFamily: 'Montserrat',
  fontStyle: FontStyle.italic,
  fontSize: size,
  color: color,
  height: 1.1,
  letterSpacing: -.044 * size,
  fontWeight: FontWeight.w900,
  fontVariations: const [FontVariation('wght', 900)],
);

ThemeData sportTheme() {
  final base = ThemeData(
    fontFamily: 'Inter',
    colorScheme: ColorScheme.fromSeed(
      seedColor: AppColors.court,
      primary: AppColors.forest,
      onPrimary: Colors.white,
      secondary: AppColors.court,
      secondaryContainer: AppColors.gold,
      onSecondaryContainer: AppColors.ink,
      error: AppColors.ember,
      onSurface: AppColors.ink,
      onSurfaceVariant: AppColors.inkSoft,
      surface: Colors.white,
      outline: AppColors.line,
      outlineVariant: AppColors.line,
      surfaceTint: Colors.transparent,
    ),
    scaffoldBackgroundColor: AppColors.chalk,
  );
  const label = TextStyle(
    fontFamily: 'Inter',
    fontSize: 14,
    fontWeight: FontWeight.w700,
    letterSpacing: -.25,
  );
  final border = OutlineInputBorder(
    borderRadius: BorderRadius.circular(10),
    borderSide: const BorderSide(color: Color(0xffb3c6bb)),
  );
  return base.copyWith(
    textTheme: base.textTheme.apply(
      bodyColor: AppColors.ink,
      displayColor: AppColors.ink,
    ),
    appBarTheme: const AppBarTheme(
      centerTitle: false,
      backgroundColor: AppColors.chalk,
      foregroundColor: AppColors.ink,
      elevation: 0,
      scrolledUnderElevation: 0,
      toolbarHeight: 64,
      titleTextStyle: TextStyle(
        fontFamily: 'Inter',
        fontSize: 17,
        fontWeight: FontWeight.w800,
        color: AppColors.ink,
      ),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        backgroundColor: AppColors.forest,
        foregroundColor: Colors.white,
        minimumSize: const Size(48, 44),
        padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 11),
        textStyle: label,
        shape: const StadiumBorder(),
      ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size(48, 44),
        foregroundColor: AppColors.court,
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 11),
        textStyle: label,
        side: const BorderSide(color: AppColors.court),
        shape: const StadiumBorder(),
      ),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(
        textStyle: label,
        foregroundColor: AppColors.court,
      ),
    ),
    chipTheme: base.chipTheme.copyWith(
      selectedColor: AppColors.gold,
      backgroundColor: Colors.white,
      showCheckmark: false,
      labelStyle: label.copyWith(color: AppColors.ink),
      side: const BorderSide(color: AppColors.line),
      shape: const StadiumBorder(),
      padding: const EdgeInsets.symmetric(vertical: 7, horizontal: 6),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: Colors.white,
      errorMaxLines: 4,
      labelStyle: const TextStyle(
        color: AppColors.inkSoft,
        fontWeight: FontWeight.w500,
      ),
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 15),
      border: border,
      enabledBorder: border,
      focusedBorder: border.copyWith(
        borderSide: const BorderSide(color: AppColors.court, width: 2),
      ),
      errorBorder: border.copyWith(
        borderSide: const BorderSide(color: AppColors.ember),
      ),
    ),
    cardTheme: CardThemeData(
      color: Colors.white,
      margin: EdgeInsets.zero,
      elevation: 0,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: const BorderSide(color: AppColors.line),
      ),
    ),
    dividerColor: AppColors.line,
  );
}

class Wordmark extends StatelessWidget {
  const Wordmark({super.key, this.size = 34});
  final double size;
  @override
  Widget build(BuildContext context) => Semantics(
    label: 'iSport',
    header: true,
    excludeSemantics: true,
    child: FittedBox(
      fit: BoxFit.scaleDown,
      alignment: Alignment.centerLeft,
      child: Transform(
        transform: Matrix4.skewX(-.05),
        alignment: Alignment.center,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            SizedBox(
              width: size * .32,
              height: size,
              child: Stack(
                clipBehavior: Clip.none,
                children: [
                  Positioned(
                    left: size * .05,
                    bottom: size * .14,
                    child: Transform(
                      alignment: Alignment.center,
                      transform: Matrix4.skewX(-.17),
                      child: Container(
                        width: size * .21,
                        height: size * .55,
                        color: AppColors.ink,
                      ),
                    ),
                  ),
                  Positioned(
                    left: size * .15,
                    bottom: size * .73,
                    child: Container(
                      width: size * .22,
                      height: size * .22,
                      decoration: const BoxDecoration(
                        color: AppColors.gold,
                        shape: BoxShape.circle,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Text(
              'Sport',
              textScaler: TextScaler.noScaling,
              style: heading(size).copyWith(height: 1),
            ),
          ],
        ),
      ),
    ),
  );
}

class ContentWidth extends StatelessWidget {
  const ContentWidth({super.key, required this.child, this.width = 860});
  final Widget child;
  final double width;
  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topCenter,
    child: ConstrainedBox(
      constraints: BoxConstraints(maxWidth: width),
      child: child,
    ),
  );
}

/// Visuel du court partagé entre les pages, comme sur le site.
class SportBanner extends StatelessWidget {
  const SportBanner({
    super.key,
    required this.title,
    this.subtitle,
    this.eyebrow,
    this.photo = 'court',
    this.compact = false,
  });
  final String title, photo;
  final String? subtitle, eyebrow;
  final bool compact;
  @override
  Widget build(BuildContext context) => Container(
    width: double.infinity,
    clipBehavior: Clip.antiAlias,
    decoration: BoxDecoration(
      color: AppColors.forest,
      borderRadius: BorderRadius.circular(18),
      image: DecorationImage(
        image: AssetImage('assets/home/$photo.webp'),
        fit: BoxFit.cover,
        alignment: const Alignment(.48, -.7),
      ),
    ),
    child: DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          colors: [Color(0xff093a30), Color(0xe4093a30), Color(0x20093a30)],
          stops: [0, .44, 1],
        ),
      ),
      child: Padding(
        padding: EdgeInsets.symmetric(
          horizontal: 20,
          vertical: compact ? 16 : 21,
        ),
        child: FractionallySizedBox(
          widthFactor: compact ? .85 : .73,
          alignment: Alignment.centerLeft,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (eyebrow != null) ...[
                Text(
                  eyebrow!,
                  style: const TextStyle(
                    color: AppColors.gold,
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
              ],
              Text(
                title,
                style: heading(compact ? 26 : 36, color: Colors.white),
              ),
              if (subtitle != null) ...[
                const SizedBox(height: 6),
                Text(
                  subtitle!,
                  style: const TextStyle(
                    color: Colors.white,
                    height: 1.3,
                    fontSize: 14,
                    fontStyle: FontStyle.italic,
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    ),
  );
}

class FeedbackBox extends StatelessWidget {
  const FeedbackBox(this.text, {super.key, this.error = false});
  final String text;
  final bool error;
  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: error ? AppColors.emberBg : AppColors.turfBg,
        borderRadius: BorderRadius.circular(10),
      ),
      child: Text(
        text,
        style: TextStyle(color: error ? AppColors.ember : AppColors.turf),
      ),
    ),
  );
}

class DateBadge extends StatelessWidget {
  const DateBadge(this.date, {super.key});
  final DateTime date;
  @override
  Widget build(BuildContext context) => Container(
    width: 57,
    padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 2),
    decoration: BoxDecoration(
      borderRadius: BorderRadius.circular(11),
      gradient: const LinearGradient(
        colors: [Color(0xffffda79), Color(0xffffe191)],
      ),
    ),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text('${date.day}', style: heading(25)),
        FittedBox(
          fit: BoxFit.scaleDown,
          child: Text(
            const [
              'janv.',
              'févr.',
              'mars',
              'avr.',
              'mai',
              'juin',
              'juil.',
              'août',
              'sept.',
              'oct.',
              'nov.',
              'déc.',
            ][date.month - 1],
            style: const TextStyle(
              color: AppColors.ink,
              fontWeight: FontWeight.w700,
              fontSize: 13,
            ),
          ),
        ),
      ],
    ),
  );
}

String sportTime(DateTime date) =>
    '${date.hour.toString().padLeft(2, '0')}h${date.minute.toString().padLeft(2, '0')}';
