import { Component, input, output } from '@angular/core';
import { DatePipe } from '@angular/common';
import { DateIdea } from '../../../core/models/date.model';
import { planned } from '../../../core/models/user-names';
import { Modal } from '../../../shared/modal/modal';
import { UserAvatar } from '../../../shared/user-avatar/user-avatar';

// Вікно чужого таємного побачення: лише дата, хто запланував і підказка.
// Змінювати його не можна — це сюрприз; після "Реалізовано" воно з'явиться в Історії як звичайне.
@Component({
  selector: 'app-secret-details',
  imports: [Modal, DatePipe, UserAvatar],
  templateUrl: './secret-details.html',
  styleUrl: './secret-details.css',
})
export class SecretDetails {
  date = input.required<DateIdea>(); // hidden = true
  closed = output<void>();

  readonly plannedVerb = planned;
}
