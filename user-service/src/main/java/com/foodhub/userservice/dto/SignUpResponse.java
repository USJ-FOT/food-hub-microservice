package com.foodhub.userservice.dto;

public class SignUpResponse {
    private String userId;
    private String email;
    private String message;
    private String redirectUrl;

    public SignUpResponse() {
    }

    public SignUpResponse(String userId, String email, String message, String redirectUrl) {
        this.userId = userId;
        this.email = email;
        this.message = message;
        this.redirectUrl = redirectUrl;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getRedirectUrl() {
        return redirectUrl;
    }

    public void setRedirectUrl(String redirectUrl) {
        this.redirectUrl = redirectUrl;
    }
}
