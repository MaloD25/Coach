package com.malo.coach.auth;

import java.io.Serializable;
import java.security.Principal;

record SessionAccount(Long id, String email, long version) implements Principal, Serializable {

    @Override
    public String getName() {
        return email;
    }
}
