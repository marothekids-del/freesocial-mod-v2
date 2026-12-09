package com.freesocial.api;

public record ApiResult<T>(boolean success, int statusCode, T data, String errorMessage) {
    public static <T> ApiResult<T> ok(int statusCode, T data) { return new ApiResult<>(true, statusCode, data, null); }
    public static <T> ApiResult<T> fail(int statusCode, String errorMessage) { return new ApiResult<>(false, statusCode, null, errorMessage); }
}
