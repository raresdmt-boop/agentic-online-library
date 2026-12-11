package ro.mycode.onlinelibrary.loans.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;

public record LoanSearchRequest(
        LoanStatus status,
        @Min(0) @Max(Integer.MAX_VALUE / LoanSearchRequest.MAX_SIZE) Integer page,
        @Min(1) @Max(LoanSearchRequest.MAX_SIZE) Integer size) {

    public static final int MAX_SIZE = 50;

    public LoanSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 12 : size;
    }
}
