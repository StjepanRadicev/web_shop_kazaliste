package com.ecommerce.project.security.jwt;

import com.ecommerce.project.security.services.UserDetailsImpl;
import com.ecommerce.project.security.services.UserDetailsServiceImpl;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

@Component
public class AuthTokenFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private UserDetailsServiceImpl userDetailsService;

    private static final Logger logger = LoggerFactory.getLogger(AuthTokenFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        logger.debug(
                "AuthTokenFilter called for URI: {}",
                request.getRequestURI()
        );

        try {

            String jwt = parseJwt(request);

            if (jwt != null) {

                // Validacija JWT tokena i dohvaćanje claimova
                Claims claims = jwtUtils.getClaimsFromJwtToken(jwt);

                String username = claims.getSubject();

                Long tokenUserId = claims.get("userId", Long.class);

                Long tokenVersion = claims.get("tokenVersion", Long.class);

                // Dohvaćanje aktualnih podataka korisnika iz baze
                UserDetailsImpl userDetails =
                        (UserDetailsImpl) userDetailsService
                                .loadUserByUsername(username);

                // Provjera blokiranja i verifikacije računa
                userDetails.validateAccountStatus();

                // Provjera identiteta i verzije tokena
                boolean validSession =
                        tokenUserId != null
                                && tokenVersion != null
                                && Objects.equals(
                                tokenUserId,
                                userDetails.getId()
                        )
                                && Objects.equals(
                                tokenVersion,
                                userDetails.getTokenVersion()
                        );

                if (validSession) {

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails,
                                    null,
                                    userDetails.getAuthorities()
                            );

                    authentication.setDetails(
                            new WebAuthenticationDetailsSource()
                                    .buildDetails(request)
                    );

                    SecurityContextHolder.getContext()
                            .setAuthentication(authentication);

                    logger.debug(
                            "Current user roles: {}",
                            userDetails.getAuthorities()
                    );

                } else {

                    SecurityContextHolder.clearContext();

                    logger.debug(
                            "Invalid JWT session for user: {}",
                            username
                    );
                }
            }

        } catch (DisabledException e) {

            SecurityContextHolder.clearContext();

            request.setAttribute("authErrorMessage", e.getMessage());

            logger.debug("Account disabled: {}", e.getMessage());

        } catch (Exception e) {

            SecurityContextHolder.clearContext();

            logger.error(
                    "Cannot set user authentication: {}",
                    e.getMessage()
            );
        }

        filterChain.doFilter(request, response);
    }

//    private String parseJwt(HttpServletRequest request) {
//        String jwt = jwtUtils.getJwtFromCookies(request);
//        logger.debug("AuthTokenFilter.java; {}", jwt);
//
//        return jwt;
//    }

    private String parseJwt(HttpServletRequest request) {
        String jwtFromCookie = jwtUtils.getJwtFromCookies(request);
        if (jwtFromCookie != null) {
            return jwtFromCookie;
        }

        String jwtFromHeader = jwtUtils.getJwtFromHeader(request);
        if (jwtFromHeader != null) {
            return jwtFromHeader;
        }

        return null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        return "/api/auth/signin".equals(request.getServletPath());
    }
}


































