package com.ecommerce.project.service;

import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.model.*;
import com.ecommerce.project.payload.AdminUserDTO;
import com.ecommerce.project.repositories.*;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final OrderRepository orderRepository;
    private final PerformanceRepository performanceRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final AddressRepository addressRepository;
    private final RoleRepository roleRepository;
    private final PerformanceSeatRepository performanceSeatRepository;

    @Transactional(readOnly = true)
    public Page<AdminUserDTO> getAllUsers(
            String search,
            Boolean blocked,
            Boolean emailVerified,
            AppRole role,
            Pageable pageable
    ) {

        String searchTerm = search == null
                ? ""
                : search.trim();

        Page<User> users = userRepository.findAdminUsers(
                searchTerm,
                blocked,
                emailVerified,
                role,
                pageable
        );

        return users.map(user -> new AdminUserDTO(
                user.getUserId(),
                user.getUserName(),
                user.getEmail(),
                user.isEmailVerified(),

                user.getRoles().stream()
                        .map(userRole -> userRole.getRoleName().name())
                        .collect(Collectors.toSet()),

                user.getCreatedAt(),
                user.isProtectedAccount(),
                user.isBlocked()
        ));
    }

    @Transactional
    public void updateUserRole(
            Long userId,
            AppRole newRole,
            String currentAdminUsername
    ) {


        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User", "userId", userId
                        )
                );

        // Zaštita vlasničkog računa
        validateProtectedAccount(user);

        // Provjera dopuštenih korisničkih uloga
        if (newRole != AppRole.ROLE_USER
                && newRole != AppRole.ROLE_ADMIN) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nedopuštena korisnička uloga."
            );
        }

        // Ako korisnik već ima traženu ulogu, nema promjene
        boolean hasSameRole =
                user.getRoles().size() == 1
                        && user.getRoles().stream().anyMatch(
                        role -> role.getRoleName() == newRole
                );

        if (hasSameRole) {
            return;
        }
        

        // Administrator ne može sam sebi ukloniti ovlasti
        if (user.getUserName().equals(currentAdminUsername)
                && newRole == AppRole.ROLE_USER) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ne možete ukloniti vlastite administratorske ovlasti."
            );
        }

        // Neverificirani korisnik ne može postati administrator
        if (newRole == AppRole.ROLE_ADMIN
                && !user.isEmailVerified()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Neverificiranom korisniku nije moguće dodijeliti administratorsku ulogu."
            );
        }


        if (newRole == AppRole.ROLE_ADMIN && user.isBlocked()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Blokiranom korisniku nije moguće dodijeliti administratorsku ulogu."
            );
        }

        // Dohvaćanje postojeće uloge iz baze
        Role role = roleRepository.findByRoleName(newRole)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Role", "roleName", newRole.name()
                        )
                );

        // Zamjena postojeće korisničke uloge
        user.getRoles().clear();
        user.getRoles().add(role);

        userRepository.save(user);
    }



    @Transactional
    public void updateUserBlockedStatus(
            Long userId,
            boolean blocked,
            String currentAdminUsername
    ) {

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User", "userId", userId
                        )
                );

        // Zaštita vlasničkog računa
        validateProtectedAccount(user);

        // Administrator ne može blokirati vlastiti račun
        if (blocked && user.getUserName().equals(currentAdminUsername)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ne možete blokirati vlastiti korisnički račun."
            );
        }

        // Ako se status ne mijenja, nema potrebe za ažuriranjem
        if (user.isBlocked() == blocked) {
            return;
        }

        if (blocked) {

            // Provjera aktivnog checkouta
            validateNoActiveCheckout(user);

            // Poništavanje svih prethodno izdanih JWT tokena
            user.setTokenVersion(user.getTokenVersion() + 1L);
        }

        // Promjena statusa korisničkog računa
        user.setBlocked(blocked);

        userRepository.save(user);
    }


    @Transactional
    public void deleteUser(
            Long userId,
            String currentAdminUsername
    ) {

        // Zaključavanje korisničkog zapisa
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User", "userId", userId
                        )
                );

        // 1. Zaštita vlasničkog računa
        validateProtectedAccount(user);

        // 2. Zabrana brisanja vlastitog računa
        if (user.getUserName().equals(currentAdminUsername)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Ne možete obrisati vlastiti korisnički račun."
            );
        }

        // 3. Brisanje je dopušteno samo običnim korisnicima
        boolean isRegularUser =
                user.getRoles().size() == 1
                        && user.getRoles().stream().anyMatch(
                        role -> role.getRoleName() == AppRole.ROLE_USER
                );

        if (!isRegularUser) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Brisanje je dopušteno samo običnim korisnicima. "
                            + "Administratoru je potrebno prvo promijeniti ulogu."
            );
        }

        // 4. Verificirani korisnik mora biti blokiran
        if (user.isEmailVerified() && !user.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Verificiranog korisnika potrebno je blokirati prije brisanja."
            );
        }

        // 5. Provjera povijesti narudžbi
        if (orderRepository.existsByEmailIgnoreCase(user.getEmail())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Korisnik ima kupljene ulaznice i ne može se obrisati."
            );
        }

        // 6. Provjera povezanih izvedbi
        if (performanceRepository.existsByUser_UserId(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Korisnik ima povezane izvedbe i ne može se obrisati."
            );
        }

        // 7. Provjera košarice
        Optional<Cart> cartOptional =
                cartRepository.findByUser_UserId(userId);

        if (cartOptional.isPresent()) {

            Cart cart = cartOptional.get();

            boolean hasActiveHeldSeats =
                    performanceSeatRepository
                            .existsByHeldByCartIdAndStatusAndHeldUntilAfter(
                                    cart.getCartId(),
                                    PerformanceSeatStatus.HELD,
                                    LocalDateTime.now(ZoneOffset.UTC)
                            );

            if (hasActiveHeldSeats) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Korisnik ima aktivno zauzeta sjedala i ne može se obrisati."
                );
            }

            if (!cart.getCartItems().isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Korisnik ima stavke u košarici i ne može se obrisati."
                );
            }
        }

        // 8. Provjera povezanih adresa
        List<Address> addresses =
                addressRepository.findByUser_UserId(userId);

        for (Address address : addresses) {

            if (orderRepository.existsByAddress_AddressId(
                    address.getAddressId()
            )) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Korisnik ima adresu povezanu s narudžbom."
                );
            }
        }

        // Sve provjere su prošle.

        // Brisanje verifikacijskih tokena
        emailVerificationTokenRepository.deleteByUser_UserId(userId);

        // Brisanje prazne košarice
        if (cartOptional.isPresent()) {

            Cart cart = cartOptional.get();

            user.setCart(null);
            cartRepository.delete(cart);
        }

        // Uklanjanje povezanih adresa
        for (Address address : addresses) {
            user.getAddresses().remove(address);
            address.setUser(null);
        }

        // Konačno brisanje korisničkog računa
        userRepository.delete(user);
        userRepository.flush();
    }



    private void validateProtectedAccount(User user) {

        if (user.isProtectedAccount()) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Zaštićeni korisnički račun nije moguće mijenjati."
            );
        }
    }

    private void validateNoActiveCheckout(User user) {

        // Provjera nedovršenih narudžbi
        boolean hasPendingOrder =
                orderRepository.existsByEmailIgnoreCaseAndOrderStatus(
                        user.getEmail(),
                        "PENDING_PAYMENT"
                );

        if (hasPendingOrder) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Korisnik ima nedovršeno plaćanje. "
                            + "Blokiranje računa trenutačno nije moguće."
            );
        }

        // Dohvaćanje košarice korisnika
        Optional<Cart> cartOptional =
                cartRepository.findByUser_UserId(user.getUserId());

        if (cartOptional.isEmpty()) {
            return;
        }

        Cart cart = cartOptional.get();

        // Provjera aktivno zauzetih sjedala
        boolean hasActiveHeldSeats =
                performanceSeatRepository
                        .existsByHeldByCartIdAndStatusAndHeldUntilAfter(
                                cart.getCartId(),
                                PerformanceSeatStatus.HELD,
                                LocalDateTime.now(ZoneOffset.UTC)
                        );

        if (hasActiveHeldSeats) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Korisnik je trenutačno u procesu kupnje ulaznica. "
                            + "Blokiranje računa trenutačno nije moguće."
            );
        }
    }
}