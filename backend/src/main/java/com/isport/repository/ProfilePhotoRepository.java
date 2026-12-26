package com.isport.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.isport.entity.ProfilePhoto;

public interface ProfilePhotoRepository extends JpaRepository<ProfilePhoto, Long> {
}
