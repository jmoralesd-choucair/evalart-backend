package com.evalart.franchises.admin.web;

public record Flash(String type, String text) {

    public static final String SUCCESS = "success";
    public static final String ERROR = "error";
}
