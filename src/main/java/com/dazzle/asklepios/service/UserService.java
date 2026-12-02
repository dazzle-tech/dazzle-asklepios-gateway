package com.dazzle.asklepios.service;

import com.dazzle.asklepios.service.dto.UserEncountersAccessDTO;
import com.dazzle.asklepios.config.Constants;
import com.dazzle.asklepios.domain.Authority;
import com.dazzle.asklepios.domain.User;
import com.dazzle.asklepios.domain.enumeration.Gender;
import com.dazzle.asklepios.domain.enumeration.JobRole;
import com.dazzle.asklepios.domain.enumeration.SecurityLevel;
import com.dazzle.asklepios.repository.AuthorityRepository;
import com.dazzle.asklepios.repository.UserRepository;
import com.dazzle.asklepios.security.AuthoritiesConstants;
import com.dazzle.asklepios.security.SecurityUtils;
import com.dazzle.asklepios.service.dto.AdminUserDTO;
import com.dazzle.asklepios.service.dto.CreatePasswordKeyValidationDTO;
import com.dazzle.asklepios.service.errors.UserAlreadyActiveException;
import org.apache.commons.lang3.RandomStringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Service class for managing users.
 */
@Service
public class UserService {

    private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;
    private static final long CREATE_PASSWORD_KEY_EXPIRATION_HOURS = 24;

    private final AuthorityRepository authorityRepository;
    private final MailService mailService;
    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuthorityRepository authorityRepository, MailService mailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authorityRepository = authorityRepository;
        this.mailService = mailService;
    }

    @Transactional
    public Mono<User> completePasswordReset(String newPassword, String key) {
        LOG.debug("Reset user password for reset key {}", key);

        if (!isPasswordSecure(newPassword)) {
            return Mono.error(new InvalidPasswordException());
        }

        return userRepository
            .findOneByResetKey(key)
            .filter(user -> user.getResetDate() != null)
            .filter(user -> user.getResetDate().isAfter(Instant.now().minus(1, ChronoUnit.DAYS)))
            .publishOn(Schedulers.boundedElastic())
            .map(user -> {
                user.setPassword(passwordEncoder.encode(newPassword));
                user.setResetKey(null);
                user.setResetDate(null);
                return user;
            })
            .flatMap(this::saveUser);
    }


    @Transactional
    public Mono<User> requestPasswordReset(String mail) {
        return startPasswordReset(userRepository.findOneByEmailIgnoreCase(mail));
    }

    /**
     * Self-service "forgot password" from the sign-in screen: finds the user by user name
     * (or by email when the value contains '@') and emails a reset link to the user's registered email.
     *
     * @return the masked registered email, or empty when no active user with an email matches.
     */
    @Transactional
    public Mono<String> requestPasswordResetByLogin(String login) {
        if (login == null || login.isBlank()) {
            return Mono.empty();
        }
        String value = login.trim();
        Mono<User> user = value.contains("@")
            ? userRepository.findOneByEmailIgnoreCase(value)
            : userRepository.findOneByLogin(value.toLowerCase());
        return startPasswordReset(user).map(found -> maskEmail(found.getEmail()));
    }

    /**
     * Hides most of an email's local part: {@code hanan@gmail.com} becomes {@code ha****@gmail.com}.
     * Local parts of 1-2 characters keep only their first character.
     */
    static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "****";
        }
        String local = email.substring(0, at);
        int visible = local.length() > 2 ? 2 : 1;
        return local.substring(0, visible) + "****" + email.substring(at);
    }

    private Mono<User> startPasswordReset(Mono<User> userLookup) {
        return userLookup
            .filter(User::isActivated)
            .filter(user -> user.getEmail() != null && !user.getEmail().isBlank())
            .publishOn(Schedulers.boundedElastic())
            .map(user -> {
                user.setResetKey(RandomUtil.generateResetKey());
                user.setResetDate(Instant.now());
                return user;
            })
            .flatMap(this::saveUser)
            .flatMap(user ->
                Mono.fromRunnable(() -> mailService.sendPasswordResetMail(user))
                    .subscribeOn(Schedulers.boundedElastic())
                    .thenReturn(user)
            );
    }

    @Transactional(readOnly = true)
    public Mono<UserEncountersAccessDTO> getUserEncountersAccess(Long userId) {
        return userRepository
            .findById(userId)
            .map(user -> new UserEncountersAccessDTO(
                user.isAllowOngoingVisit(),
                user.isCanUnDischargeUrgentCare(),
                user.isCanUnCompleteEncounter(),
                user.isCanReturnClaimForResubmit(),
                user.isCanCancelServiceBeforeInvoice(),
                user.isCanEditSubmittedPrescription(),
                user.isCanCollectZeroPayment(),
                user.isCanSettleClaimAccount()
            ));
    }


    @Transactional
    public Mono<UserEncountersAccessDTO> updateUserEncountersAccess(
        Long userId,
        UserEncountersAccessDTO accessDTO
    ) {
        return userRepository
            .findById(userId)
            .map(user -> {
                user.setAllowOngoingVisit(accessDTO.isAllowOngoingVisit());
                user.setCanUnDischargeUrgentCare(accessDTO.isCanUnDischargeUrgentCare());
                user.setCanUnCompleteEncounter(accessDTO.isCanUnCompleteEncounter());
                user.setCanReturnClaimForResubmit(accessDTO.isCanReturnClaimForResubmit());
                user.setCanCancelServiceBeforeInvoice(accessDTO.isCanCancelServiceBeforeInvoice());
                user.setCanEditSubmittedPrescription(accessDTO.isCanEditSubmittedPrescription());
                user.setCanCollectZeroPayment(accessDTO.isCanCollectZeroPayment());
                user.setCanSettleClaimAccount(accessDTO.isCanSettleClaimAccount());

                return user;
            })
            .flatMap(this::saveUser)
            .map(user -> new UserEncountersAccessDTO(
                user.isAllowOngoingVisit(),
                user.isCanUnDischargeUrgentCare(),
                user.isCanUnCompleteEncounter(),
                user.isCanReturnClaimForResubmit(),
                user.isCanCancelServiceBeforeInvoice(),
                user.isCanEditSubmittedPrescription(),
                user.isCanCollectZeroPayment(),
                user.isCanSettleClaimAccount()
            ));
    }

    @Transactional
    public Mono<User> createUser(AdminUserDTO userDTO) {
        User user = new User();
        user.setLogin(userDTO.getLogin().toLowerCase());
        user.setFirstName(userDTO.getFirstName());
        user.setLastName(userDTO.getLastName());
        if (userDTO.getEmail() != null) {
            user.setEmail(userDTO.getEmail().toLowerCase());
        }
        user.setImageUrl(userDTO.getImageUrl());
        user.setPhoneNumber(userDTO.getPhoneNumber());
        user.setBirthDate(userDTO.getBirthDate());
        user.setGender(userDTO.getGender());
        user.setJobRole(userDTO.getJobRole());
        if (userDTO.getSecurityAccessLevel() == null) {
            user.setSecurityAccessLevel(SecurityLevel.NORMAL_1);
        }
        user.setLangKey(userDTO.getLangKey() == null ? Constants.DEFAULT_LANGUAGE : userDTO.getLangKey());

        return Mono.fromCallable(() -> {
                // Do NOT generate or email a raw password
                // Keep password unusable until user sets it
                user.setPassword(passwordEncoder.encode(RandomUtil.generatePassword())); // placeholder
                user.setActivated(false);

                // Token for one-time create-password link
                String token = RandomUtil.generateResetKey();
                user.setResetKey(token);
                user.setResetDate(Instant.now());

                return token;
            })
            .subscribeOn(Schedulers.boundedElastic())
            .flatMap(token ->
                saveUser(user)
                    .flatMap(savedUser -> sendWelcomeEmail(savedUser, token).thenReturn(savedUser))
            )
            .doOnNext(savedUser -> LOG.debug("Created user {} and sent create-password email", savedUser.getLogin()));
    }


    private Mono<Void> sendWelcomeEmail(User user, String token) {
        if (user.getEmail() == null) {
            return Mono.empty();
        }
        return Mono.fromRunnable(() -> mailService.sendOneTimeSetPasswordLinkMail(user, token))
            .subscribeOn(Schedulers.boundedElastic())
            .then();
    }




    /**
     * Update all information for a specific user, and return the modified user.
     *
     * @param userDTO user to update.
     * @return updated user.
     */
    @Transactional
    public Mono<AdminUserDTO> updateUser(AdminUserDTO userDTO) {
        return userRepository
            .findById(userDTO.getId())
            .map(user -> {
                user.setFirstName(userDTO.getFirstName());
                user.setLastName(userDTO.getLastName());

                if (userDTO.getEmail() != null) {
                    user.setEmail(userDTO.getEmail().toLowerCase());
                }

                user.setImageUrl(userDTO.getImageUrl());
                user.setActivated(userDTO.isActivated());
                user.setLangKey(userDTO.getLangKey());
                user.setPhoneNumber(userDTO.getPhoneNumber());
                user.setBirthDate(userDTO.getBirthDate());
                user.setGender(userDTO.getGender());
                user.setJobRole(userDTO.getJobRole());

                if (userDTO.getSecurityAccessLevel() == null) {
                    user.setSecurityAccessLevel(SecurityLevel.NORMAL_1);
                }

                user.setAllowOngoingVisit(userDTO.isAllowOngoingVisit());
                user.setCanUnDischargeUrgentCare(userDTO.isCanUnDischargeUrgentCare());
                user.setCanUnCompleteEncounter(userDTO.isCanUnCompleteEncounter());

                Set<Authority> managedAuthorities = user.getAuthorities();
                managedAuthorities.clear();

                return user;
            })
            .flatMap(this::saveUser)
            .doOnNext(user -> LOG.debug("Update Information for User by admin: {}", user))
            .map(AdminUserDTO::new);
    }

    @Transactional
    public Mono<Void> deleteUser(String login) {
        return userRepository
            .findOneByLogin(login)
            .flatMap(user -> userRepository.delete(user).thenReturn(user))
            .doOnNext(user -> LOG.debug("Deleted User: {}", user))
            .then();
    }

    /**
     * Update basic information (first name, last name, email, language) for the current user.
     *
     * @param firstName first name of user.
     * @param lastName  last name of user.
     * @param email     email id of user.
     * @param langKey   language key.
     * @param imageUrl  image URL of user.
     * @return a completed {@link Mono}.
     */
    @Transactional
    public Mono<Void> updateUser(
        String firstName,
        String lastName,
        String email,
        String langKey,
        String imageUrl,
        String phoneNumber,
        java.time.LocalDate birthDate,
        Gender gender,
        JobRole jobRole

    ) {
        return SecurityUtils.getCurrentUserLogin()
            .flatMap(userRepository::findOneByLogin)
            .flatMap(user -> {
                user.setFirstName(firstName);
                user.setLastName(lastName);
                if (email != null) {
                    user.setEmail(email.toLowerCase());
                }
                user.setLangKey(langKey);
                user.setImageUrl(imageUrl);

                user.setPhoneNumber(phoneNumber);
                user.setBirthDate(birthDate);
                user.setGender(gender);
                user.setJobRole(jobRole);

                return saveUser(user);
            })
            .doOnNext(user -> LOG.debug("Update Information for User by user: {}", user))
            .then();
    }

    @Transactional
    public Mono<User> saveUser(User user) {
        return SecurityUtils.getCurrentUserLogin()
            .switchIfEmpty(Mono.just(Constants.SYSTEM))
            .flatMap(login -> {
                if (user.getCreatedBy() == null) {
                    user.setCreatedBy(login);
                }
                user.setLastModifiedBy(login);

                return userRepository
                    .save(user);
            });
    }

    @Transactional
    public Mono<Void> changePassword(String currentClearTextPassword, String newPassword) {
        return SecurityUtils.getCurrentUserLogin()
            .flatMap(userRepository::findOneByLogin)
            .publishOn(Schedulers.boundedElastic())
            .map(user -> {
                String currentEncryptedPassword = user.getPassword();
                if (!passwordEncoder.matches(currentClearTextPassword, currentEncryptedPassword)) {
                    throw new InvalidPasswordException();
                }
                String encryptedPassword = passwordEncoder.encode(newPassword);
                user.setPassword(encryptedPassword);
                return user;
            })
            .flatMap(this::saveUser)
            .doOnNext(user -> LOG.debug("Changed password for User: {}", user))
            .then();
    }

    @Transactional(readOnly = true)
    public Flux<AdminUserDTO> getAllManagedUsers(Pageable pageable) {
        return userRepository.findAllWithAuthorities(pageable).map(AdminUserDTO::new);
    }

    @Transactional(readOnly = true)
    public Mono<Long> countManagedUsers() {
        return userRepository.count();
    }

    @Transactional(readOnly = true)
    public Mono<User> getUserWithAuthoritiesByLogin(String login) {
        return userRepository.findOneWithAuthoritiesByLogin(login);
    }

    @Transactional(readOnly = true)
    public Mono<User> getUserWithAuthorities() {
        return SecurityUtils.getCurrentUserLogin()
            .flatMap(user -> SecurityUtils.getCurrentUserFacility()
                .flatMap(facilityId ->
                    userRepository.findOneWithAuthoritiesByLoginAndFacilityId(user, facilityId)
                        .switchIfEmpty(Mono.error(new NotValidTokenException("User could not be found for the provided login and facility"))))
            )
            .switchIfEmpty(Mono.error(new NotValidTokenException("User login or facility not found")));
    }

    /**
     * Gets a list of all the authorities.
     * @return a list of all the authorities.
     */
    @Transactional(readOnly = true)
    public Flux<String> getAuthorities() {
        return authorityRepository.findAll().map(Authority::getName);
    }

    public Flux<AdminUserDTO> getActiveAdmins(Pageable pageable) {
        return getAllManagedUsers(pageable)
            .filter(AdminUserDTO::isActivated)
            .filter(dto -> dto.getAuthorities() != null && dto.getAuthorities().contains(AuthoritiesConstants.ADMIN));
    }



    public final class RandomUtil {
        private static final int DEF_COUNT = 20;
        private static final SecureRandom SECURE_RANDOM = new SecureRandom();

        private RandomUtil() {
        }

        public static String generateRandomAlphanumericString() {
            return RandomStringUtils.random(20, 0, 0, true, true, null, SECURE_RANDOM);
        }

        public static String generatePassword() {
            return generateRandomAlphanumericString();
        }

        public static String generateResetKey() {
            return generateRandomAlphanumericString();
        }

        static {
            SECURE_RANDOM.nextBytes(new byte[64]);
        }
    }
    public Mono<User> completeCreatePassword(String newPassword, String key) {
        if (!isPasswordSecure(newPassword)) {
            return Mono.error(new InvalidPasswordException());
        }

        return userRepository
            .findOneByResetKey(key)
            .filter(user -> user.getResetDate() != null)
            .filter(user -> user.getResetDate().isAfter(
                Instant.now().minus(CREATE_PASSWORD_KEY_EXPIRATION_HOURS, ChronoUnit.HOURS)
            ))
            .flatMap(user -> {
                if (Boolean.TRUE.equals(user.isActivated())) {
                    return Mono.error(new UserAlreadyActiveException());
                }

                user.setPassword(passwordEncoder.encode(newPassword));
                user.setActivated(true);

                // one-time use
                user.setResetKey(null);
                user.setResetDate(null);

                return userRepository.save(user);
            });
    }



    @Transactional(readOnly = true)
    public Mono<CreatePasswordKeyValidationDTO> validateCreatePasswordKey(String key) {
        return userRepository
            .findOneByResetKey(key)
            .map(user -> {
                boolean activated = Boolean.TRUE.equals(user.isActivated());
                boolean passwordAlreadySet = user.getPassword() != null;

                boolean notExpired =
                    user.getResetDate() != null &&
                        user.getResetDate().isAfter(
                            Instant.now().minus(CREATE_PASSWORD_KEY_EXPIRATION_HOURS, ChronoUnit.HOURS)
                        );

                boolean valid = notExpired && !activated;

                String message;
                if (!notExpired) message = "TOKEN_INVALID_OR_EXPIRED";
                else if (activated) message = "USER_ALREADY_ACTIVE";
                else message = "OK";

                return new CreatePasswordKeyValidationDTO(valid, activated, passwordAlreadySet, message);
            })
            .switchIfEmpty(Mono.just(new CreatePasswordKeyValidationDTO(false, false, false, "TOKEN_NOT_FOUND")));
    }



    private static final Pattern STRONG_PASSWORD_PATTERN = Pattern.compile(
        "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&#_.-])[A-Za-z\\d@$!%*?&#_.-]{8,}$"
    );

    private static boolean isPasswordSecure(String password) {
        return password != null && STRONG_PASSWORD_PATTERN.matcher(password).matches();
    }

    public Flux<User> findByIds(List<Long> ids) {
        LOG.debug("[BULK FIND USERS] idsCount={} ids={}",
            ids == null ? 0 : ids.size(), ids);

        return userRepository.findAllById(ids)
            .doOnNext(u -> LOG.debug("[BULK FIND USERS] found user id={}", u.getId()));
    }

    @Transactional
    public Mono<Void> resendCreatePasswordEmail(String login) {
        return userRepository
            .findOneByLogin(login.toLowerCase())
            .switchIfEmpty(Mono.error(new RuntimeException("User not found")))
            .flatMap(user -> {

                if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                    return Mono.error(new RuntimeException("User email is missing"));
                }

                if (Boolean.TRUE.equals(user.isActivated())) {
                    return Mono.error(new RuntimeException("User is already activated"));
                }

                Instant now = Instant.now();

                String token = user.getResetKey();

                boolean hasValidToken =
                    token != null &&
                        user.getResetDate() != null &&
                        user.getResetDate().isAfter(
                            now.minus(CREATE_PASSWORD_KEY_EXPIRATION_HOURS, ChronoUnit.HOURS)
                        );

                if (!hasValidToken) {
                    token = RandomUtil.generateResetKey();
                    user.setResetKey(token);
                    user.setResetDate(now);
                }

                String finalToken = token;

                return saveUser(user)
                    .flatMap(savedUser ->
                        Mono.fromRunnable(() ->
                                mailService.sendOneTimeSetPasswordLinkMail(savedUser, finalToken)
                            )
                            .subscribeOn(Schedulers.boundedElastic())
                            .then()
                    );
            });
    }
    @Transactional
    public Mono<Void> toggleActivation(String login) {
        return userRepository
            .findOneByLogin(login.toLowerCase())
            .switchIfEmpty(Mono.error(new RuntimeException("User not found")))
            .flatMap(user -> {

                boolean newState = !Boolean.TRUE.equals(user.isActivated());
                user.setActivated(newState);

                if (!newState) {
                    user.setResetKey(null);
                    user.setResetDate(null);
                }

                return userRepository.save(user);
            })
            .then();
    }
}
