package com.example.websecurity.security;

import com.example.websecurity.persistence.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;


@Service
public class JwtService {

    // Tajni kljuc za potpisivanje JWT tokena, ucitava se iz application.properties
    @Value("${websec.jwt-secret}")
    private String secretKey;

    // Izvlaci korisnicko ime (email) iz JWT tokena
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    // Generise novi access token za korisnika sa dodatnim claimovima (userId, tokenType)
    public String generateAccessToken(User user) {
        Map<String, Object> extraClaims = new HashMap<>();
        extraClaims.put("userId", user.getId());
        extraClaims.put("tokenType", "ACCESS");

        return Jwts.builder()
                .setClaims(extraClaims)
                .setSubject(user.getEmail())
                .setIssuedAt(new Date())
                .signWith(getSignInKey())
                .compact();
    }

    // Proverava da li je token validan — verifikacija potpisa se vrsi u extractAllClaims()
    // Ovde se dodatno proverava da li username iz tokena odgovara ucitanom korisniku
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return username.equals(userDetails.getUsername());
    }

    // Genericki pomocnik koji iz tokena izvlaci vrednost zadatog claima
    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        final Claims claims = extractAllClaims(token);
        return resolver.apply(claims);
    }

    // Izvlaci vrednost dodatnog claima po imenu
    public String extractExtraClaim(String claimName, String token) {
        return extractAllClaims(token).get(claimName, String.class);
    }

    // POPRAVKA RANJIVOSTI:
    // Ranija implementacija je samo Base64 dekodovala payload deo tokena bez ikakve
    // verifikacije potpisa, sto je napadacu omogucavalo da:
    //   1. Izmeni payload (npr. promeni "sub" u email drugog korisnika)
    //   2. Potpise token proizvoljnim secret-om (ili uopste ne proveri potpis)
    //   3. Sistem bi prihvatio takav token kao validan
    //
    // Ispravka: koristi se Jwts.parserBuilder() sa server secret-om koji verifikuje
    // HMAC potpis pre nego sto se claims uopste procitaju. Ako potpis ne odgovara,
    // baca se SignatureException i zahtev se odbija.
    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignInKey())  // verifikacija HMAC potpisa
                .build()
                .parseClaimsJws(token)          // baca SignatureException ako potpis ne odgovara
                .getBody();
    }

    // Dekoduje Base64 secret i kreira HMAC-SHA kljuc za potpisivanje/verifikaciju
    private Key getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
