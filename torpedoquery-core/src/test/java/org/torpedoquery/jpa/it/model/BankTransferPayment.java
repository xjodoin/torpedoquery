package org.torpedoquery.jpa.it.model;

import java.math.BigDecimal;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("BANK")
public class BankTransferPayment extends Payment {

    private String iban;

    protected BankTransferPayment() {
    }

    public BankTransferPayment(BigDecimal amount, String iban) {
        super(amount);
        this.iban = iban;
    }

    public String getIban() {
        return iban;
    }
}
