package com.nodeshare;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeShareBuildSmokeTest {

    private static final int CLASSFILE_MAGIC = 0xCAFEBABE;
    private static final int JAVA_21_CLASSFILE_MAJOR_VERSION = 65;

    NodeShareBuildSmokeTest() {
    }

    @Test
    void applicationClassHasSpringBootApplicationAnnotation() {
        assertTrue(
                NodeShareApplication.class.isAnnotationPresent(SpringBootApplication.class),
                "NodeShareApplication must be annotated with @SpringBootApplication"
        );
    }

    @Test
    void applicationClassTargetsJava21Bytecode() throws IOException {
        try (InputStream rawStream = NodeShareApplication.class.getResourceAsStream("NodeShareApplication.class")) {
            assertNotNull(rawStream, "Compiled NodeShareApplication.class resource must be present on the classpath");
            try (DataInputStream dataInput = new DataInputStream(rawStream)) {
                int magic = dataInput.readInt();
                dataInput.readUnsignedShort(); // minor_version
                int majorVersion = dataInput.readUnsignedShort();

                assertEquals(CLASSFILE_MAGIC, magic, "Classfile magic header must equal 0xCAFEBABE");
                assertEquals(JAVA_21_CLASSFILE_MAJOR_VERSION, majorVersion, "Classfile major version must be 65 (Java 21)");
            }
        }
    }
}
