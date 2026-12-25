# Decode your first registers

In this tutorial you write a small program that gives names to the registers of a pump, turns registers into values
and turns a value back into registers. You see how a value that does not fit is refused. You need no network and no
device.

You need JDK 21 or later and Maven 3.9 or later.

## 1. Make a project

Make a Maven project and add the dependency `modbus-client`, as
[its README](https://github.com/monindo/modbus-java-client#add-the-dependency) shows. It brings `modbus-common`, the
library of this tutorial.

## 2. Write the program

Save this text as `FirstPointMap.java`, in the Java source directory of the project:

```java
import com.monindo.protocol.modbus.RegisterValues;
import com.monindo.protocol.modbus.points.Point;
import com.monindo.protocol.modbus.points.PointMap;
import com.monindo.protocol.modbus.points.PointValue;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;

public final class FirstPointMap {

    private static final String CSV = """
            name,address,type,order,scale,measure
            temperature,hr:0,int16,abcd,0.1,degC
            flow,hr:1,float32,cdab,1,m3/h
            """;

    public static void main(String[] args) throws IOException {
        PointMap map = PointMap.readCsv(new StringReader(CSV)).requireValid();
        Point temperature = map.find("temperature").orElseThrow();
        Point flow = map.find("flow").orElseThrow();

        // The registers that a device could give: 1 for the temperature, 2 for the flow.
        print(temperature, RegisterValues.of(215));
        print(flow, RegisterValues.of(0x0000, 0x4148));

        RegisterValues setpoint = temperature.encode(PointValue.of(new BigDecimal("19.5")));
        System.out.println("19.5 is register value " + setpoint.get(0));

        try {
            temperature.encode(PointValue.of(new BigDecimal("19.55")));
        } catch (IllegalArgumentException e) {
            System.out.println("19.55 is refused");
        }
    }

    private static void print(Point point, RegisterValues registers) {
        if (point.decode(registers) instanceof PointValue.Decimal number) {
            System.out.println(point.name() + ": " + number.value() + " " + point.measure().orElse(""));
        }
    }
}
```

## 3. Run it

Run the program. It prints:

```text
temperature: 21.5 degC
flow: 12.5 m3/h
19.5 is register value 195
19.55 is refused
```

## 4. Look at what happened

- A Modbus register holds 16 bits and has no name and no type. The CSV text gives them. `hr:0` is the first holding
  register.
- The temperature has the scale 0.1. The register value 215 is 21.5.
- The flow uses two registers. The word order `cdab` says that the device sends the least significant register first.
- The program cannot write 19.55 with a scale of 0.1. The library refuses the value and does not round it.

## 5. Use the wrong word order

1. In the CSV text, change `cdab` to `abcd`.
2. Run the program again. The flow is now a very small number, not 12.5.

A wrong word order causes no error. Always compare one value with the display of the device.

## Next steps

- [Point map reference](../reference/point-map.md): all columns and types.
- [Data types reference](../reference/data-types.md): word orders and decimals.
- Read the registers of a real device with
  [modbus-java-client](https://github.com/monindo/modbus-java-client).
