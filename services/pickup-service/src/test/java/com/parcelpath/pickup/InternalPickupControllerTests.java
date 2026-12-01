package com.parcelpath.pickup;

import com.parcelpath.pickup.controller.InternalPickupController;
import com.parcelpath.pickup.service.PickupService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import com.parcelpath.pickup.dto.IssueOtpRequest;
import org.mockito.Mockito;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InternalPickupControllerTests {
    @Test void rejectsMissingOrIncorrectServiceCredential(){
        PickupService service=Mockito.mock(PickupService.class);
        var controller=new InternalPickupController(service,"a-private-service-token-longer-than-32");
        assertThrows(ResponseStatusException.class,()->controller.issue("wrong", "key", new IssueOtpRequest(null,null)));
        Mockito.verifyNoInteractions(service);
    }
}
