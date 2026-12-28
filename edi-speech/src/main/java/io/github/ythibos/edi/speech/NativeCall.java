package io.github.ythibos.edi.speech;

@FunctionalInterface
public interface NativeCall<T> {

    T call() throws Throwable;

    @SuppressWarnings("java:S1181") // MethodHandle.invokeExact declares Throwable, and a native call has no narrower failure to catch
    static <T> T made(String failure, NativeCall<T> call) {
        try {
            return call.call();
        } catch (Throwable cause) {
            throw new SpeechFailure(failure, cause);
        }
    }

    @SuppressWarnings("java:S1181") // MethodHandle.invokeExact declares Throwable, and a native call has no narrower failure to catch
    static void performed(String failure, Step step) {
        try {
            step.run();
        } catch (Throwable cause) {
            throw new SpeechFailure(failure, cause);
        }
    }

    @FunctionalInterface
    interface Step {

        void run() throws Throwable;
    }
}
