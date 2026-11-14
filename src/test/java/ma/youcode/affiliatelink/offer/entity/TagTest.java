package ma.youcode.affiliatelink.offer.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TagTest {

    @Test
    @DisplayName("Un tag est enregistré en minuscules et sans espaces superflus")
    void shouldNormalizeTagNameToLowerCase() {
        Tag tag = new Tag("  SmartPhone  ");

        assertThat(tag.getName()).isEqualTo("smartphone");
    }

    @Test
    @DisplayName("Deux tags de même nom normalisé sont égaux (pas de doublon logique)")
    void shouldTreatNormalizedNamesAsEqual() {
        Tag first = new Tag("IA");
        Tag second = new Tag("ia");

        assertThat(first).isEqualTo(second);
        assertThat(first.hashCode()).isEqualTo(second.hashCode());
    }
}
