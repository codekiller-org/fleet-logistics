package com.fleet.logistics.model;

public class FleetEnums {

    public enum UserRole {
        ADMIN, DISPATCHER, DRIVER
    }

    public enum UserStatus {
        ACTIVE, INACTIVE
    }

    public enum VehicleStatus {
        AVAILABLE, ON_TRIP, MAINTENANCE
    }

    public enum DeliveryStatus {
        PENDING, ASSIGNED, PICKED_UP, IN_TRANSIT, DELIVERED, FAILED
    }
}
