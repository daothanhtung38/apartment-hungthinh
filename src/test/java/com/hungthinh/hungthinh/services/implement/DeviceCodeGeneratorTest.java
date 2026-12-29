package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.models.entities.support.DeviceCodeGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DeviceCodeGeneratorTest {
    @ParameterizedTest
    @CsvSource({"Tủ lạnh,tl", "Máy giặt,mg", "Điều hòa,dh", "Camera,c", "Tủ lạnh Samsung 01,tls", "123,tb"})
    void generatesVietnameseInitialsAndElevenDigitsFromId(String name, String prefix) {
        assertEquals(prefix + "-02913071837", DeviceCodeGenerator.fromNameAndId(name, new UUID(0, 2913071837L)));
    }
}
