package com.challenge.customers.mapper;

import com.challenge.customers.dto.request.CustomerCreateRequest;
import com.challenge.customers.dto.response.CustomerResponse;
import com.challenge.customers.entity.Customer;

public final class CustomerMapper {

    private CustomerMapper() {
    }

    public static Customer toEntity(CustomerCreateRequest request, String demonym) {
        return new Customer(
                request.firstName(),
                request.secondName(),
                request.firstLastName(),
                request.secondLastName(),
                request.email(),
                request.address(),
                request.phone(),
                request.country(),
                demonym);
    }

    public static CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFirstName(),
                customer.getSecondName(),
                customer.getFirstLastName(),
                customer.getSecondLastName(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getPhone(),
                customer.getCountry(),
                customer.getDemonym());
    }
}
