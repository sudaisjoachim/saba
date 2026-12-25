package com.saba.api.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "restaurant_receipt_settings")
public class RestaurantReceiptSettings {

    @Id
    @Column(name = "restaurant_id")
    private UUID restaurantId;

    @Column(name = "legal_name", nullable = false, length = 255)
    private String legalName;

    @Column(name = "display_name", length = 255)
    private String displayName;

    @Column(name = "logo_url", columnDefinition = "text")
    private String logoUrl;

    @Column(name = "tax_identifier_label", length = 64)
    private String taxIdentifierLabel;

    @Column(name = "tax_identifier", length = 100)
    private String taxIdentifier;

    @Column(name = "address_text", columnDefinition = "text")
    private String addressText;

    @Column(length = 50)
    private String phone;

    @Column(length = 254)
    private String email;

    @Column(length = 2048)
    private String website;

    @Column(name = "header_text", length = 1000)
    private String headerText;

    @Column(name = "footer_text", length = 1000)
    private String footerText;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected RestaurantReceiptSettings() {
    }

    public RestaurantReceiptSettings(
            UUID restaurantId,
            String legalName,
            String displayName,
            String logoUrl,
            String taxIdentifierLabel,
            String taxIdentifier,
            String addressText,
            String phone,
            String email,
            String website,
            String headerText,
            String footerText
    ) {
        this.restaurantId = restaurantId;
        update(
                legalName,
                displayName,
                logoUrl,
                taxIdentifierLabel,
                taxIdentifier,
                addressText,
                phone,
                email,
                website,
                headerText,
                footerText
        );
    }

    public void update(
            String legalName,
            String displayName,
            String logoUrl,
            String taxIdentifierLabel,
            String taxIdentifier,
            String addressText,
            String phone,
            String email,
            String website,
            String headerText,
            String footerText
    ) {
        this.legalName = legalName;
        this.displayName = displayName;
        this.logoUrl = logoUrl;
        this.taxIdentifierLabel = taxIdentifierLabel;
        this.taxIdentifier = taxIdentifier;
        this.addressText = addressText;
        this.phone = phone;
        this.email = email;
        this.website = website;
        this.headerText = headerText;
        this.footerText = footerText;
    }

    public UUID getRestaurantId() { return restaurantId; }
    public String getLegalName() { return legalName; }
    public String getDisplayName() { return displayName; }
    public String getLogoUrl() { return logoUrl; }
    public String getTaxIdentifierLabel() { return taxIdentifierLabel; }
    public String getTaxIdentifier() { return taxIdentifier; }
    public String getAddressText() { return addressText; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getWebsite() { return website; }
    public String getHeaderText() { return headerText; }
    public String getFooterText() { return footerText; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}

