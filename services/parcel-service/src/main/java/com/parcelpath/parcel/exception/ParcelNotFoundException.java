package com.parcelpath.parcel.exception;

public class ParcelNotFoundException extends RuntimeException {
    public ParcelNotFoundException() {
        super("Parcel was not found.");
    }
}
