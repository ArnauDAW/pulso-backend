package com.pulso.business;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** Configuración del negocio (una sola fila, id = 1). */
@Entity
@Table(name = "business_settings")
public class BusinessSettings {

    @Id
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer id = 1;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 20)
    private BusinessType businessType;

    @Column(nullable = false, length = 160)
    private String tagline;

    @Column(name = "primary_color", nullable = false, length = 7)
    private String primaryColor;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Column(name = "class_term", nullable = false, length = 30)
    private String classTerm;

    @Column(name = "class_term_plural", nullable = false, length = 30)
    private String classTermPlural;

    @Column(name = "member_term", nullable = false, length = 30)
    private String memberTerm;

    @Column(name = "member_term_plural", nullable = false, length = 30)
    private String memberTermPlural;

    @Column(length = 120)
    private String street;

    @Column(length = 60)
    private String city;

    @Column(name = "postal_code", length = 10)
    private String postalCode;

    @Column(length = 30)
    private String phone;

    @Column(length = 120)
    private String email;

    @Column(name = "instagram_url", length = 300)
    private String instagramUrl;

    @Column(name = "module_classes", nullable = false)
    private boolean moduleClasses = true;

    @Column(name = "module_training", nullable = false)
    private boolean moduleTraining = true;

    @Column(name = "module_fees", nullable = false)
    private boolean moduleFees = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BusinessType getBusinessType() { return businessType; }
    public void setBusinessType(BusinessType businessType) { this.businessType = businessType; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public String getPrimaryColor() { return primaryColor; }
    public void setPrimaryColor(String primaryColor) { this.primaryColor = primaryColor; }
    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }
    public String getClassTerm() { return classTerm; }
    public void setClassTerm(String classTerm) { this.classTerm = classTerm; }
    public String getClassTermPlural() { return classTermPlural; }
    public void setClassTermPlural(String classTermPlural) { this.classTermPlural = classTermPlural; }
    public String getMemberTerm() { return memberTerm; }
    public void setMemberTerm(String memberTerm) { this.memberTerm = memberTerm; }
    public String getMemberTermPlural() { return memberTermPlural; }
    public void setMemberTermPlural(String memberTermPlural) { this.memberTermPlural = memberTermPlural; }
    public String getStreet() { return street; }
    public void setStreet(String street) { this.street = street; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getInstagramUrl() { return instagramUrl; }
    public void setInstagramUrl(String instagramUrl) { this.instagramUrl = instagramUrl; }
    public boolean isModuleClasses() { return moduleClasses; }
    public void setModuleClasses(boolean moduleClasses) { this.moduleClasses = moduleClasses; }
    public boolean isModuleTraining() { return moduleTraining; }
    public void setModuleTraining(boolean moduleTraining) { this.moduleTraining = moduleTraining; }
    public boolean isModuleFees() { return moduleFees; }
    public void setModuleFees(boolean moduleFees) { this.moduleFees = moduleFees; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
