package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TagTest {
    private static final Tag HOUSES = new Tag("houses", "Houses", Map.of("fr", "Maisons"));
    private static final Tag TOWERS = new Tag("towers", "Towers", Map.of());

    @Test
    void theNameUsesTheLanguageOfTheGameOrTheDefaultName() {
        assertEquals("Maisons", HOUSES.name("fr_fr"));
        assertEquals("Maisons", HOUSES.name("fr_ca"));
        assertEquals("Houses", HOUSES.name("de_de"));
        assertEquals("Towers", TOWERS.name("fr"));
    }

    @Test
    void findsATagByItsNameOrItsId() {
        List<Tag> tags = List.of(HOUSES, TOWERS);
        assertEquals(tags, Tag.find(tags, " ", "fr_fr"));
        assertEquals(List.of(HOUSES), Tag.find(tags, "MAIS", "fr_fr"));
        assertEquals(List.of(HOUSES), Tag.find(tags, "house", "fr_fr"));
        assertEquals(List.of(), Tag.find(tags, "castle", "fr_fr"));
    }
}
