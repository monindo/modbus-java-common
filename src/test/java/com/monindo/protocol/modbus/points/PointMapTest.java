package com.monindo.protocol.modbus.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.WordOrder;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Tag;
import org.junit.jupiter.api.Test;

class PointMapTest {

    private static PointMap.CsvResult read(String csv) throws IOException {
        return PointMap.readCsv(new StringReader(csv));
    }

    @Test
    void mapsKeepOrderAndFindByName() {
        Point a = Point.coil("a", 1).build();
        Point b = Point.coil("b", 0).build();
        PointMap map = PointMap.of(a, b);
        assertThat(map).containsExactly(a, b).hasToString("PointMap[2 points]");
        assertThat(map.find("b")).contains(b);
        assertThat(map.find("B")).isEmpty();
        assertThat(map).isEqualTo(PointMap.of(List.of(a, b))).hasSameHashCodeAs(PointMap.of(a, b))
                .isNotEqualTo(PointMap.of(b, a)).isNotEqualTo("map");
    }

    @Test
    void refusesNamesThatAFileCannotHold() {
        for (String name : new String[] {"hr:5", "40001", "#a", "hr:70000"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> PointMap.of(Point.coil(name, 0).build()));
        }
        Point a = Point.coil("a", 0).build();
        assertThatIllegalArgumentException().isThrownBy(() -> PointMap.of(a, a));
        List<Point> many = IntStream.rangeClosed(0, PointMap.MAX_POINTS)
                .mapToObj(i -> Point.coil("p" + i, 0).build()).toList();
        assertThatIllegalArgumentException().isThrownBy(() -> PointMap.of(many));
    }

    @Test
    void writesAndReadsEveryPart() throws IOException {
        PointMap map = PointMap.of(
                Point.holdingRegister("flow, \"main\"", 3).unit(new UnitId(7)).type(ValueType.FLOAT32)
                        .wordOrder(WordOrder.DCBA).scale(new BigDecimal("1E+1")).offset(new BigDecimal("-0.50"))
                        .measure("m3/h").build(),
                Point.inputRegister("label", 9).type(ValueType.STRING).length(8).build(),
                Point.coil("run", 0).build(), Point.discreteInput("alarm", 65535).build());
        StringBuilder out = new StringBuilder();
        map.toCsv(out);
        assertThat(read(out.toString()).requireValid()).isEqualTo(map);
    }

    @Test
    void readsBothAddressFormsAndIgnoresCommentsAndBom() throws IOException {
        PointMap map = read("\uFEFFNAME, Address\r\n# comment\r\n\r\na,00001\r\nb,100002\nc,30003\rd,40004\n"
                + "e,c:5\nf,discrete:6\ng,input:7\nh,holding-register:8").requireValid();
        assertThat(map.points()).extracting(Point::address).containsExactly(0, 1, 2, 3, 5, 6, 7, 8);
        assertThat(map.points()).extracting(p -> p.table().label())
                .containsExactly("coil", "di", "ir", "hr", "coil", "di", "ir", "hr");
    }

    @Test
    void aBadLineGivesNoPointAndAProblem() throws IOException {
        String[] bad = {",hr:1", "a,", "a,xx:1", "a,hr:x", "a,hr:", "a,20001", "a,40000", "a,hr:65536",
            "\"a,hr:1", "\"a\"b,hr:1", "a,hr:1,256", "a,hr:1,x", "a,hr:1,,int8", "a,hr:1,,,x", "a,hr:1,,,,abdc",
            "a,hr:1,,,,,x", "a,hr:1,,,,,0", "a,hr:1,,,,,," + "1".repeat(71), "a,hr:1,,,,,,x", "#,hr:1,,,,,,,,",
            "hr:2,hr:1", "\"#a\",hr:1", "a,hr:1,,,,,,,,extra"};
        for (String line : bad) {
            PointMap.CsvResult r = read("name,address,unit,type,length,order,scale,offset,measure\n"
                    + (line.startsWith("#") ? "x" + line : line));
            assertThat(r.map().size()).as(line).isZero();
            assertThat(r.problems()).as(line).hasSize(1).allMatch(p -> p.startsWith("line 2: "));
            assertThatIllegalArgumentException().isThrownBy(r::requireValid);
        }
        assertThat(read("name,address\na,hr:1\na,hr:2").problems()).containsExactly("line 3: the name is also on line 2");
    }

    @Test
    void aBadHeaderGivesNothing() throws IOException {
        for (String header : new String[] {"", "name", "address", "name,address,color", "name,address,name",
            "\"name,address"}) {
            PointMap.CsvResult r = read(header.isEmpty() ? "" : header + "\na,hr:1");
            assertThat(r.map().size()).as(header).isZero();
            assertThat(r.problems()).as(header).hasSize(1);
        }
    }

    @Test
    void limitsHold() throws IOException {
        assertThat(read("name,address\n" + "a".repeat(PointCsv.MAX_LINE + 1)).problems())
                .containsExactly("line 2: a line is longer than 4096 characters");
        assertThat(read("name,address\n" + "\n".repeat(PointCsv.MAX_CHARS)).problems())
                .singleElement().asString().contains("longer than");
        assertThat(read("name,address\n" + "x\n".repeat(200)).problems()).hasSize(PointCsv.MAX_PROBLEMS + 1)
                .last().isEqualTo("more problems are not listed");
        StringBuilder many = new StringBuilder("name,address\n");
        for (int i = 0; i <= PointMap.MAX_POINTS; i++) {
            many.append('p').append(i).append(",hr:1\n");
        }
        PointMap.CsvResult r = read(many.toString());
        assertThat(r.map().size()).isEqualTo(PointMap.MAX_POINTS);
        assertThat(r.problems()).hasSize(1);
    }

    @Tag("security")
    @Property(seed = "20261222", tries = 2000)
    void anyTextGivesAResult(@ForAll String text) throws IOException {
        List<String> problems = new ArrayList<>();
        for (String csv : new String[] {text, "name,address,unit,type,length,order,scale,offset,measure\n" + text}) {
            problems.addAll(read(csv).problems());
        }
        assertThat(problems).allMatch(p -> p.startsWith("line ") || p.startsWith("more "));
    }

    @Test
    void theBitColumnIsWrittenOnlyWhenAPointUsesIt() throws IOException {
        String old = "name,unit,address,type,length,order,scale,offset,measure\r\na,,hr:1,uint16,1,abcd,1,0,\r\n";
        PointMap without = PointMap.readCsv(new StringReader(old)).requireValid();
        StringBuilder out = new StringBuilder();
        without.toCsv(out);
        assertThat(out).hasToString(old);

        PointMap map = PointMap.readCsv(new StringReader("name,address,type,bit\nrun,hr:7,bool,3\nany,hr:8,bool,\n"
                + "alarm,hr:7,,4\nn,hr:9,uint64,\n")).requireValid();
        assertThat(map.find("run").orElseThrow().bit()).hasValue(3);
        assertThat(map.find("any").orElseThrow().bit()).isEmpty();
        assertThat(map.find("alarm").orElseThrow().type()).isEqualTo(ValueType.BOOL);
        StringBuilder again = new StringBuilder();
        map.toCsv(again);
        assertThat(again.toString()).startsWith("name,unit,address,type,length,order,scale,offset,measure,bit\r\n");
        assertThat(PointMap.readCsv(new StringReader(again.toString())).requireValid()).isEqualTo(map);
        assertThat(PointMap.readCsv(new StringReader("name,address,bit\na,hr:1,16\n")).problems()).hasSize(1);
    }
}
