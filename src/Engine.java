package app.milenote;
import java.nio.*;
final class Engine {
    static { System.loadLibrary("mileage"); }
    static native double analyze(ByteBuffer rows, int count);
}
