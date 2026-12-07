package io.github.viveksadhu9725.helpdesk.category;

/**
 * Checks whether any ticket currently references a category so deleting an in-use category
 * deactivates it instead of breaking foreign keys.
 */
@FunctionalInterface
public interface CategoryUsageCheck {

	boolean existsTicketsWithCategory(long categoryId);

}
