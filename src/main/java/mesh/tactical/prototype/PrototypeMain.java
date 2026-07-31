package mesh.tactical.prototype;

/** Safe executable smoke entry point; radio, durable storage and endpoint sessions remain P0-gated. */
public final class PrototypeMain {
    public static void main(String[] args) throws Exception {
        System.out.println("TACTICAL MESH core prototype 0.1");
        FunctionalScenario.Result result = new FunctionalScenario().run();
        System.out.printf("Host scenario A—R1—R2—B: relays=%d, remainingHops=%d, status=%s%n",
                result.relaysTraversed(), result.remainingHops(), result.status());
        System.out.println("No central server. Android radio/crypto/storage adapters are not enabled until OD-01/05/06 close.");
    }
}
