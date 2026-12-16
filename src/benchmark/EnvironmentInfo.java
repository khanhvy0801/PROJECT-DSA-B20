package benchmark;

public class EnvironmentInfo {

    public static String describe() {
        String java = System.getProperty("java.version");
        String os = System.getProperty("os.name");
        int cores = Runtime.getRuntime().availableProcessors();
        long maxHeapMb = Runtime.getRuntime().maxMemory() / (1024 * 1024);

        return "Java " + java + ", OS " + os + ", cores " + cores + ", max heap " + maxHeapMb + " MB";
    }

    public static void print() {
        System.out.println(describe());
    }
}
