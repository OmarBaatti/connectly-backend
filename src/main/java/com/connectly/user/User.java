package com.connectly.user;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, unique = true, length = 30)
    private String username;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 50)
    private String firstName;

    @Column(nullable = false, length = 50)
    private String lastName;

    private String profileImageUrl;

    /** Whether this user appears in the people list. Their messages and profile page are unaffected. */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean listed = true;

    /** Whether anyone can start a private chat with this user. When off, only friends (and people they wrote to first) can. */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean allowStrangerMessages = true;

    /** Whether others can see when this user is online. */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean showOnline = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    @Column(nullable = false, updatable = false)
    private Instant registeredAt = Instant.now();

    /** Set when the person deleted their account; the row stays as an anonymous stub (see AccountService). */
    private Instant deletedAt;

    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private UserLocation location;

    public User(String email, String username, String passwordHash, String firstName, String lastName) {
        this.email = email;
        this.username = username;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
    }
}
