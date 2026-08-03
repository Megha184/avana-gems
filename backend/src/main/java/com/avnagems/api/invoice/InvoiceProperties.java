package com.avnagems.api.invoice;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Business identity printed on GST invoices, bound from {@code avna.invoice.*}.
 *
 * <p>These values are static configuration: together with the stored order data they
 * fully determine an invoice's content, so repeated downloads of the same order's
 * invoice always render identical documents (Requirement 6.8).</p>
 */
@Component
@Validated
@ConfigurationProperties(prefix = "avna.invoice")
public class InvoiceProperties {

    /** Business GSTIN printed in the invoice header. */
    @NotBlank(message = "avna.invoice.gstin must not be blank")
    private String gstin;

    /** Registered legal name of the business printed in the invoice header. */
    @NotBlank(message = "avna.invoice.legal-name must not be blank")
    private String legalName;

    /** Registered business address printed in the invoice header. */
    private String address;

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }
    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
