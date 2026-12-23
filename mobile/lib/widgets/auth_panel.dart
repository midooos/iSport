import 'package:material_ui/material_ui.dart';

import '../app.dart';
import 'welcome_text.dart';

class AuthPanel extends StatelessWidget {
  const AuthPanel({
    super.key,
    required this.formKey,
    required this.children,
    required this.busy,
    this.register = false,
    this.notice,
    this.error,
  });
  final GlobalKey<FormState> formKey;
  final List<Widget> children;
  final bool register, busy;
  final String? notice, error;

  @override
  Widget build(BuildContext context) {
    void openHome() => Navigator.pushNamed(context, AppRoutes.home);
    void switchPage() => Navigator.pushReplacementNamed(
      context,
      register ? AppRoutes.login : AppRoutes.register,
    );
    final fields = Padding(
      padding: const EdgeInsets.all(22),
      child: Form(
        key: formKey,
        child: AutofillGroup(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(register ? 'Inscription' : 'Connexion', style: heading(30)),
              const SizedBox(height: 5),
              if (register)
                const Text(
                  'Crée ton compte pour rejoindre des événements.',
                  style: TextStyle(color: AppColors.inkSoft),
                )
              else
                WelcomeText(
                  builder: (message) => Text(
                    '$message Content de te revoir.',
                    style: const TextStyle(color: AppColors.inkSoft),
                  ),
                ),
              if (error != null || notice != null) ...[
                const SizedBox(height: 12),
                FeedbackBox(error ?? notice!, error: error != null),
              ],
              const SizedBox(height: 20),
              ...children,
              const SizedBox(height: 6),
              Wrap(
                alignment: WrapAlignment.center,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text(
                    register
                        ? 'Tu as déjà un compte ?'
                        : 'Pas encore de compte ?',
                    style: const TextStyle(color: AppColors.inkSoft),
                  ),
                  TextButton(
                    key: Key(
                      register ? 'register-back-login' : 'login-register',
                    ),
                    onPressed: busy ? null : switchPage,
                    child: Text(register ? 'Se connecter' : "S'inscrire"),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
    return Scaffold(
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, box) {
            final wide = box.maxWidth >= 720;
            final photo = Container(
              alignment: Alignment.bottomLeft,
              height: wide
                  ? null
                  : register
                  ? 102
                  : 148,
              decoration: const BoxDecoration(
                color: AppColors.forest,
                image: DecorationImage(
                  image: AssetImage('assets/home/court.webp'),
                  fit: BoxFit.cover,
                  alignment: Alignment(.62, -.5),
                ),
              ),

              child: Container(
                width: double.infinity,
                alignment: Alignment.bottomLeft,
                padding: EdgeInsets.all(wide ? 26 : 18),
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: wide ? Alignment.bottomCenter : Alignment.centerLeft,
                    end: wide ? Alignment.topCenter : Alignment.centerRight,
                    colors: const [
                      Color(0xff083629),
                      Color(0xa0083629),
                      Color(0x00083629),
                    ],
                  ),
                ),
                child: FittedBox(
                  fit: BoxFit.scaleDown,
                  alignment: Alignment.bottomLeft,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Trouve ton sport.',
                        style: heading(wide ? 34 : 25, color: Colors.white),
                      ),
                      Text(
                        'Rejoins le jeu.',
                        style: heading(wide ? 34 : 25, color: AppColors.gold),
                      ),
                    ],
                  ),
                ),
              ),
            );
            return SingleChildScrollView(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              child: ContentWidth(
                width: wide ? 980 : 485,
                child: Column(
                  children: [
                    SizedBox(
                      height: 64,
                      child: Row(
                        children: [
                          Expanded(
                            child: Align(
                              alignment: Alignment.centerLeft,
                              child: TextButton(
                                onPressed: busy ? null : openHome,
                                style: TextButton.styleFrom(
                                  padding: EdgeInsets.zero,
                                ),
                                child: const Wordmark(),
                              ),
                            ),
                          ),
                          TextButton(
                            onPressed: busy ? null : openHome,
                            child: const Text('Accueil'),
                          ),
                        ],
                      ),
                    ),
                    ConstrainedBox(
                      constraints: BoxConstraints(
                        minHeight: (box.maxHeight - 80).clamp(
                          0,
                          double.infinity,
                        ),
                      ),
                      child: Center(
                        child: Padding(
                          padding: const EdgeInsets.only(bottom: 12),
                          child: Card(
                            clipBehavior: Clip.antiAlias,
                            child: wide
                                ? IntrinsicHeight(
                                    child: Row(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.stretch,
                                      children: [
                                        Expanded(flex: 46, child: photo),
                                        Expanded(flex: 54, child: fields),
                                      ],
                                    ),
                                  )
                                : Column(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [photo, fields],
                                  ),
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}
