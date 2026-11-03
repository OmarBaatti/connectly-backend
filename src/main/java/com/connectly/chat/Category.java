package com.connectly.chat;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Interest category (readers, IT, fitness, ...). Each one has an interest chat room. */
@Entity
@Table(name = "categories")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    @Column(length = 255)
    private String description;

    /** A default icon: one emoji, shown when the category has no uploaded image. */
    @Column(length = 16)
    private String emoji;

    /** The icon an admin uploaded; takes the place of the emoji. */
    private String imageUrl;

    public Category(String name, String description) {
        this.name = name;
        this.description = description;
    }
}
