package com.challenge.customers.dto.request;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Partial update payload. Only email, address, phone and country are accepted.
 * Presence is tracked explicitly so omitted fields are left untouched while
 * fields sent as null or blank are rejected.
 */
@ValidCustomerUpdate
@Schema(name = "CustomerUpdateRequest", description = "Partial customer update. Omitted fields keep their current value; provided fields cannot be null or blank.")
public class CustomerUpdateRequest {

    private boolean emailPresent;

    @Email(message = "must be a well-formed email address")
    @Size(max = 254, message = "must be at most 254 characters")
    private String email;

    private boolean addressPresent;

    @Size(max = 255, message = "must be at most 255 characters")
    private String address;

    private boolean phonePresent;

    @Size(max = 30, message = "must be at most 30 characters")
    private String phone;

    private boolean countryPresent;

    @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter ISO 3166-1 alpha-2 code")
    private String country;

    @JsonSetter("email")
    public void setEmail(String email) {
        this.emailPresent = true;
        this.email = RequestNormalizer.normalizeEmail(email);
    }

    @JsonSetter("address")
    public void setAddress(String address) {
        this.addressPresent = true;
        this.address = RequestNormalizer.trimToNull(address);
    }

    @JsonSetter("phone")
    public void setPhone(String phone) {
        this.phonePresent = true;
        this.phone = RequestNormalizer.trimToNull(phone);
    }

    @JsonSetter("country")
    public void setCountry(String country) {
        this.countryPresent = true;
        this.country = RequestNormalizer.normalizeCountry(country);
    }

    @Schema(description = "New unique email address", examples = "new.email@example.com")
    public String getEmail() {
        return email;
    }

    @Schema(description = "New street address", examples = "Avenida Independencia 45, Santo Domingo")
    public String getAddress() {
        return address;
    }

    @Schema(description = "New contact phone number", examples = "+1 809 555 0100")
    public String getPhone() {
        return phone;
    }

    @Schema(description = "New ISO 3166-1 alpha-2 country code", examples = "DO")
    public String getCountry() {
        return country;
    }

    public boolean hasEmail() {
        return emailPresent;
    }

    public boolean hasAddress() {
        return addressPresent;
    }

    public boolean hasPhone() {
        return phonePresent;
    }

    public boolean hasCountry() {
        return countryPresent;
    }

    public boolean hasAnyField() {
        return emailPresent || addressPresent || phonePresent || countryPresent;
    }
}
