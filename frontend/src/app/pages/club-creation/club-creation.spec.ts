import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ClubCreation } from './club-creation';

describe('ClubCreation', () => {
  let component: ClubCreation;
  let fixture: ComponentFixture<ClubCreation>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ClubCreation]
    })
    .compileComponents();

    fixture = TestBed.createComponent(ClubCreation);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
