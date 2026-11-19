package com.dazzle.asklepios.service.dto;

import com.dazzle.asklepios.config.Constants;
import com.dazzle.asklepios.domain.Authority;
import com.dazzle.asklepios.domain.User;
import com.dazzle.asklepios.domain.enumeration.Gender;
import com.dazzle.asklepios.domain.enumeration.JobRole;
import com.dazzle.asklepios.domain.enumeration.SecurityLevel;
import com.dazzle.asklepios.security.AuthoritiesConstants;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A DTO representing a user, with his authorities.
 */
@Data
public class AdminUserDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;


    @Pattern(regexp = Constants.LOGIN_REGEX)
    @Size(min = 1, max = 50)
    private String login;

    @Size(max = 50)
    private String firstName;

    @Size(max = 50)
    private String lastName;

    @NotBlank(message = "Email can not to be Null")
    @Email
    @Size(min = 5, max = 254)
    private String email;

    @Size(max = 256)
    private String imageUrl;

    private boolean activated = false;

    @Size(min = 2, max = 10)
    private String langKey;

    private String createdBy;

    private Instant createdDate;

    private String lastModifiedBy;

    private Instant lastModifiedDate;

    private Set<String> authorities;


    @Size(max = 20)
    private String phoneNumber;

    private java.time.LocalDate birthDate;

    private Gender gender;
    @NotNull(message = "Job Role can not to be Null")
    private JobRole jobRole;
    private SecurityLevel securityAccessLevel;
    private boolean isAdmin;
    private boolean allowOngoingVisit;
    private boolean canUnDischargeUrgentCare;
    private boolean canUnCompleteEncounter;
    private boolean canReturnClaimForResubmit;
    private boolean canCancelServiceBeforeInvoice;
    private boolean canEditSubmittedPrescription;
    private boolean canCollectZeroPayment;
    private boolean canSettleClaimAccount;

    public AdminUserDTO() {
    }

    public AdminUserDTO(User user) {
        this.id = user.getId();
        this.login = user.getLogin();
        this.firstName = user.getFirstName();
        this.lastName = user.getLastName();
        this.email = user.getEmail();
        this.activated = user.isActivated();
        this.imageUrl = user.getImageUrl();
        this.langKey = user.getLangKey();
        this.createdBy = user.getCreatedBy();
        this.createdDate = user.getCreatedDate();
        this.lastModifiedBy = user.getLastModifiedBy();
        this.lastModifiedDate = user.getLastModifiedDate();

        this.authorities = user.getAuthorities()
            .stream()
            .map(Authority::getName)
            .collect(Collectors.toSet());

        this.isAdmin = this.authorities.contains(AuthoritiesConstants.ADMIN);

        this.phoneNumber = user.getPhoneNumber();
        this.birthDate = user.getBirthDate();
        this.gender = user.getGender();
        this.jobRole = user.getJobRole();
        this.securityAccessLevel = user.getSecurityAccessLevel();
        this.allowOngoingVisit = user.isAllowOngoingVisit();
        this.canUnDischargeUrgentCare = user.isCanUnDischargeUrgentCare();
        this.canUnCompleteEncounter = user.isCanUnCompleteEncounter();
        this.canReturnClaimForResubmit = user.isCanReturnClaimForResubmit();
        this.canCancelServiceBeforeInvoice = user.isCanCancelServiceBeforeInvoice();
        this.canEditSubmittedPrescription = user.isCanEditSubmittedPrescription();
        this.canCollectZeroPayment = user.isCanCollectZeroPayment();
        this.canSettleClaimAccount = user.isCanSettleClaimAccount();
    }

}
