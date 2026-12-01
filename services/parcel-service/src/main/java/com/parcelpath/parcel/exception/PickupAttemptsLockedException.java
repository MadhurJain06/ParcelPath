package com.parcelpath.parcel.exception;
public class PickupAttemptsLockedException extends RuntimeException { public PickupAttemptsLockedException(){super("OTP verification attempts are exhausted. Request a replacement code after the cooldown.");} }
