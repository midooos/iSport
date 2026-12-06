/// Utilisateur connecté : { id, login, email } (voir docs/api-contract.md).
class User {
  const User({required this.id, required this.login, required this.email});

  final int id;
  final String login;
  final String email;

  factory User.fromJson(Map<String, dynamic> json) {
    return User(
      id: (json['id'] as num).toInt(),
      login: json['login'] as String,
      email: json['email'] as String,
    );
  }
}
