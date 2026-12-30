package com.isport.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import com.isport.dto.ChangePasswordRequest;
import com.isport.dto.UpdateProfileRequest;
import com.isport.entity.User;
import com.isport.entity.ProfilePhoto;
import com.isport.repository.ProfilePhotoRepository;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.isport.dto.UserResponse;
import com.isport.dto.UserStatsResponse;
import com.isport.exception.ApiException;
import com.isport.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    @org.springframework.beans.factory.annotation.Autowired private com.isport.community.Identities identities;

    private final PasswordEncoder passwordEncoder;
    private final ProfilePhotoRepository photos;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       ProfilePhotoRepository photos) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.photos = photos;
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> getPhoto(Long userId) {
        return photos.findById(userId).map(ProfilePhoto::getImage);
    }

    @Transactional
    public void savePhoto(Long userId, byte[] image) {
        User owner = lockUser(userId);
        photos.findById(userId).ifPresentOrElse(
            photo -> photo.replace(image),
            () -> photos.save(new ProfilePhoto(owner, image)));
    }

    @Transactional
    public void deletePhoto(Long userId) {
        lockUser(userId);
        photos.deleteById(userId);
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = lockUser(userId);
        String login = request.login().strip();
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (!user.getEmail().equals(email) && userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
        }
        if (!user.getLogin().equals(login) && userRepository.existsByLogin(login)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ce nom d'utilisateur est déjà utilisé");
        }
        if (!user.getEmail().equals(email) && identities != null) identities.changingAddress(userId);
        user.updateProfile(login, email);
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La confirmation ne correspond pas au mot de passe");
        }
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le mot de passe dépasse la limite de 72 octets");
        }
        User user = lockUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le mot de passe actuel est incorrect");
        }
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    @Transactional(readOnly = true)
    public UserStatsResponse getCurrentUserStats(Long userId) {
        return userRepository.findStatsById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
    }

    // US-18 : profil de l'utilisateur connecté
    // Si le compte n'existe plus (token d'un compte supprimé), on répond 401 comme pour un token invalide
    public UserResponse getCurrentUser(Long userId) {
        return userRepository.findById(userId)
            .map(UserResponse::from)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Vous devez être connecté"));
    }
}
