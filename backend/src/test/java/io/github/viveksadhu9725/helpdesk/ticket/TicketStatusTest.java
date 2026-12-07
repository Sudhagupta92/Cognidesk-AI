package io.github.viveksadhu9725.helpdesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TicketStatusTest {

	@Test
	void openAllowsWorkflowTransitions() {
		assertThat(TicketStatus.OPEN.canTransitionTo(TicketStatus.IN_PROGRESS)).isTrue();
		assertThat(TicketStatus.OPEN.canTransitionTo(TicketStatus.WAITING_FOR_CUSTOMER)).isTrue();
		assertThat(TicketStatus.OPEN.canTransitionTo(TicketStatus.RESOLVED)).isTrue();
		assertThat(TicketStatus.OPEN.canTransitionTo(TicketStatus.CLOSED)).isTrue();
	}

	@Test
	void inProgressAndWaitingFollowWorkflow() {
		assertThat(TicketStatus.IN_PROGRESS.canTransitionTo(TicketStatus.WAITING_FOR_CUSTOMER)).isTrue();
		assertThat(TicketStatus.IN_PROGRESS.canTransitionTo(TicketStatus.RESOLVED)).isTrue();
		assertThat(TicketStatus.IN_PROGRESS.canTransitionTo(TicketStatus.OPEN)).isFalse();

		assertThat(TicketStatus.WAITING_FOR_CUSTOMER.canTransitionTo(TicketStatus.IN_PROGRESS)).isTrue();
		assertThat(TicketStatus.WAITING_FOR_CUSTOMER.canTransitionTo(TicketStatus.RESOLVED)).isTrue();
		assertThat(TicketStatus.WAITING_FOR_CUSTOMER.canTransitionTo(TicketStatus.OPEN)).isFalse();
	}

	@Test
	void resolvedCanCloseOrReopenAndClosedIsTerminal() {
		assertThat(TicketStatus.RESOLVED.canTransitionTo(TicketStatus.CLOSED)).isTrue();
		assertThat(TicketStatus.RESOLVED.canTransitionTo(TicketStatus.IN_PROGRESS)).isTrue();
		assertThat(TicketStatus.RESOLVED.canTransitionTo(TicketStatus.OPEN)).isTrue();

		for (TicketStatus next : TicketStatus.values()) {
			assertThat(TicketStatus.CLOSED.canTransitionTo(next)).isFalse();
		}
		assertThat(TicketStatus.OPEN.canTransitionTo(null)).isFalse();
	}

}
