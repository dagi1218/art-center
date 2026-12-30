package com.artcenter.nfr;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared helpers for ART-115 NFR verification tests.
 */
final class NfrIntegrationSupport {

    static final String PASSWORD = "StrongPassword123!";

    private NfrIntegrationSupport() {
    }

    static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    static String uniquePhone() {
        return "+2519" + String.format("%08d", Math.floorMod(UUID.randomUUID().hashCode(), 100_000_000));
    }

    static UserAccount createActiveUser(
            UserAccountRepository users,
            UserRoleRepository roles,
            PasswordEncoder passwordEncoder,
            String email,
            String role
    ) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                uniquePhone(),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        users.save(user);
        roles.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        if (!"BUYER".equals(role)) {
            roles.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        }
        return user;
    }

    static MvcResult login(MockMvc mockMvc, String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    static Cookie accessCookie(MockMvc mockMvc, String email) throws Exception {
        return login(mockMvc, email).getResponse().getCookie("artcenter_access");
    }

    static Artwork seedDraft(ArtworkRepository artworks, UserAccount artist, String title) {
        return artworks.save(Artwork.createDraft(
                UUID.randomUUID(),
                artist.getId(),
                "Artist",
                title,
                "Oil",
                "10 x 10 cm",
                2024,
                LocalDate.of(2024, 1, 1),
                new BigDecimal("100"),
                "Painting",
                title,
                "/image.jpg",
                true,
                Set.of("nfr")
        ));
    }

    static Artwork publish(ArtworkRepository artworks, Artwork artwork, Visibility visibility) {
        artwork.publish(visibility);
        return artworks.save(artwork);
    }

    static byte[] pngBytes() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
}
