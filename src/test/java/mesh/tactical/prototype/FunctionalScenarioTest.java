package mesh.tactical.prototype;

import mesh.tactical.core.DeliveryTracker;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FunctionalScenarioTest {
    @Test void traversesTwoRelaysAndDeliversOnlyAfterEndToEndReceipt() throws Exception {
        FunctionalScenario.Result result = new FunctionalScenario().run();
        assertEquals(2, result.relaysTraversed());
        assertEquals(6, result.remainingHops());
        assertEquals(DeliveryTracker.Status.DELIVERED, result.status());
    }
}
