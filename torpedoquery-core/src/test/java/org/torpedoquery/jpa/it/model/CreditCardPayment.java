package org.torpedoquery.jpa.it.model;

import java.math.BigDecimal;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("CARD")
public class CreditCardPayment extends Payment {

    private String lastFour;

    protected CreditCardPayment() {
    }

    public CreditCardPayment(BigDecimal amount, String lastFour) {
        super(amount);
        this.lastFour = lastFour;
    }

    public String getLastFour() {
        return lastFour;
    }
}
