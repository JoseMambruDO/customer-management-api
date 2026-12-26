package com.challenge.customers.exception;

public class CountryDemonymNotFoundException extends RuntimeException {

    //En caso de que no existe gentilicio en espano (esp), debe devolver la version en ingles, en caso contraio excepcion mensaje controlado
    public CountryDemonymNotFoundException(String countryCode) {
        super("No Spanish or English demonym is available for country: " + countryCode);
    }
}
