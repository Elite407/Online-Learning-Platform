package com.olp.dto;

/**
 * Step 63 / FR-I50 — Request payload for saving/updating instructor bank or UPI payout details
 * along with mandatory PAN/tax identity details (DR-PY07).
 */
public class PayoutAccountUpsertRequest {

    private String accountType; // "BANK" or "UPI"
    private String accountHolderName;
    private String accountNumber; // BANK only (never persisted raw)
    private String ifscCode;      // BANK only
    private String bankName;      // BANK only
    private String upiId;         // UPI only (never persisted raw)
    private String panNumber;     // Required tax/identity detail (never persisted raw)
    private String gstin;         // Optional GSTIN
    private String taxResidencyCountry; // Defaults to "IN"
    private boolean consent;
    private String changeReason;

    public PayoutAccountUpsertRequest() {}

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }

    public String getAccountHolderName() { return accountHolderName; }
    public void setAccountHolderName(String accountHolderName) { this.accountHolderName = accountHolderName; }

    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }

    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }

    public String getPanNumber() { return panNumber; }
    public void setPanNumber(String panNumber) { this.panNumber = panNumber; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getTaxResidencyCountry() { return taxResidencyCountry; }
    public void setTaxResidencyCountry(String taxResidencyCountry) { this.taxResidencyCountry = taxResidencyCountry; }

    public boolean isConsent() { return consent; }
    public void setConsent(boolean consent) { this.consent = consent; }

    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }
}
