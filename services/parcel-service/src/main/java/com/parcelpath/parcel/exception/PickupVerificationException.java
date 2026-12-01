package com.parcelpath.parcel.exception;
public class PickupVerificationException extends RuntimeException {
    private final String resultCode;
    public PickupVerificationException(String resultCode){super("Pickup code could not be verified.");this.resultCode=resultCode;}
    public String getResultCode(){return resultCode;}
}
