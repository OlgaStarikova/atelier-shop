package studio.gavrilova.shop.i18n;

/** One language version of an entity's texts: a row of a *_translations table. */
public interface Translation {

    /** Language tag from app.i18n.locales, e.g. "en". */
    String getLocale();
}
