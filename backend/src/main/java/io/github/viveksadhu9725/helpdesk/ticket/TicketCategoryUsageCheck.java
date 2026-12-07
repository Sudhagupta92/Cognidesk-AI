package io.github.viveksadhu9725.helpdesk.ticket;

import org.springframework.stereotype.Component;

import io.github.viveksadhu9725.helpdesk.category.CategoryUsageCheck;

@Component
class TicketCategoryUsageCheck implements CategoryUsageCheck {

	private final TicketRepository tickets;

	TicketCategoryUsageCheck(TicketRepository tickets) {
		this.tickets = tickets;
	}

	@Override
	public boolean existsTicketsWithCategory(long categoryId) {
		return tickets.existsByCategoryId(categoryId);
	}

}
