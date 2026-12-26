package org.torpedoquery.jpa.it.model;

import jakarta.persistence.Embeddable;

@Embeddable
public record AddressRecord(String city, String country, String postalCode) {
}
