package com.ebank.credittelegram;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class TelegramFlowTest {
 @Test void interruptedDepositNeverCallsCreation() throws Exception {var m=mock(McpClient.class);when(m.call(eq("getMyCreditRequests"),anyMap())).thenReturn(new ObjectMapper().createArrayNode());var f=new TelegramFlow(m);f.message(42,"/credit");f.message(42,"30000");f.message(42,"36");f.message(42,"oui");f.message(42,"/cancel");verify(m,never()).call(eq("createCreditRequest"),anyMap());}
 @Test void explicitConfirmationCallsCreationOnlyOnce() throws Exception {var m=mock(McpClient.class);var j=new ObjectMapper();when(m.call(eq("getMyCreditRequests"),anyMap())).thenReturn(j.createArrayNode());when(m.call(eq("createCreditRequest"),anyMap())).thenReturn(j.readTree("{\"reference\":\"CR-TEST\",\"status\":\"PENDING\"}"));var f=new TelegramFlow(m);f.message(42,"/credit");f.message(42,"30000");f.message(42,"36");assertTrue(f.message(42,"CONFIRMER").contains("CR-TEST"));f.message(42,"CONFIRMER");verify(m,times(1)).call(eq("createCreditRequest"),anyMap());}
}
