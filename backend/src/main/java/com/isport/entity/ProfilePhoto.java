package com.isport.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

// Table séparée pour ne pas charger l'image à chaque lecture d'un utilisateur.
@Entity
@Table(name = "profile_photos")
public class ProfilePhoto {
    @Id
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] image;

    protected ProfilePhoto() {}

    public ProfilePhoto(User user, byte[] image) {
        this.user = user;
        this.image = image;
    }

    public byte[] getImage() {
        return image;
    }

    public void replace(byte[] image) {
        this.image = image;
    }
}
