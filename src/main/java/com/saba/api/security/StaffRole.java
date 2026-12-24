package com.saba.api.security;

public enum StaffRole {
    EMPLOYEE,
    MANAGER,
    OWNER;

    public boolean includes(StaffRole required) {
        return ordinal() >= required.ordinal();
    }
}

