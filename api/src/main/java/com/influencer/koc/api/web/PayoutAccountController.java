package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.ManagePayoutAccountUseCase;
import com.influencer.koc.core.domain.model.PayoutAccount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** KOC khai tài khoản ngân hàng nhận thù lao (business bấm thanh toán → payment-service chi vào đây). */
@RestController
@RequestMapping("/api/v1/payout-accounts")
@PreAuthorize("hasRole('KOC')")
public class PayoutAccountController {

    private final ManagePayoutAccountUseCase useCase;
    private final GetKocProfileQuery kocProfileQuery;

    public PayoutAccountController(ManagePayoutAccountUseCase useCase, GetKocProfileQuery kocProfileQuery) {
        this.useCase = useCase;
        this.kocProfileQuery = kocProfileQuery;
    }

    @GetMapping("/mine")
    public Response getMine(@AuthenticationPrincipal Jwt jwt) {
        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        return useCase.findByKocId(kocId).map(Response::of).orElse(Response.EMPTY);
    }

    @PutMapping("/mine")
    public Response upsertMine(@Valid @RequestBody Request request, @AuthenticationPrincipal Jwt jwt) {
        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        return Response.of(useCase.upsertMine(kocId, new ManagePayoutAccountUseCase.UpsertCommand(
                request.bankBin(), request.accountNumber(), request.accountHolderName())));
    }

    public record Request(@NotBlank @Size(max = 6) String bankBin,
                          @NotBlank @Size(max = 40) String accountNumber,
                          @NotBlank @Size(max = 100) String accountHolderName) {
    }

    /** Trả đủ số tài khoản cho chính KOC (để kiểm lại); configured=false khi chưa khai. */
    public record Response(boolean configured, String bankBin, String accountNumber, String accountHolderName) {
        static final Response EMPTY = new Response(false, null, null, null);

        static Response of(PayoutAccount a) {
            return new Response(true, a.getBankBin(), a.getAccountNumber(), a.getAccountHolderName());
        }
    }
}
