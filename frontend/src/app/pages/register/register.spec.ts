import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Register } from './register';

describe('Register', () => {
  let component: Register;
  let fixture: ComponentFixture<Register>;
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Register],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Register);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);

    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should reject an invalid email', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'email-invalide',
      password: 'TestCoach2026!',
      confirmPassword: 'TestCoach2026!',
    });

    expect(component.registerForm.controls.email.invalid).toBe(true);
    expect(component.canSubmit).toBe(false);
  });

  it('should reject a password shorter than 8 characters', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'coach@example.com',
      password: '1234',
      confirmPassword: '1234',
    });

    expect(component.registerForm.controls.password.invalid).toBe(true);
    expect(component.canSubmit).toBe(false);
  });

  it('should reject different passwords', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'coach@example.com',
      password: 'TestCoach2026!',
      confirmPassword: 'AutreMotDePasse2026!',
    });

    expect(component.passwordsMatch).toBe(false);
    expect(component.canSubmit).toBe(false);
  });

  it('should accept a valid form', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'coach@example.com',
      password: 'TestCoach2026!',
      confirmPassword: 'TestCoach2026!',
    });

    expect(component.registerForm.valid).toBe(true);
    expect(component.passwordsMatch).toBe(true);
    expect(component.canSubmit).toBe(true);
  });
  it('should register a user successfully', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'coach@example.com',
      password: 'TestCoach2026!',
      confirmPassword: 'TestCoach2026!',
    });

    component.onSubmit();

    // 1. Vérifier l'initialisation CSRF
    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    expect(csrfRequest.request.method).toBe('GET');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    // 2. Vérifier la requête d'inscription
    const registerRequest = httpMock.expectOne('/api/auth/register');

    expect(registerRequest.request.method).toBe('POST');

    expect(registerRequest.request.body).toEqual({
      username: 'CoachTest',
      email: 'coach@example.com',
      password: 'TestCoach2026!',
    });

    // 3. Simuler la réponse de Spring Boot
    registerRequest.flush({
      id: 1,
      username: 'CoachTest',
      email: 'coach@example.com',
    }, {
      status: 201,
      statusText: 'Created',
    });

    // 4. Vérifier le résultat
    expect(component.successMessage()).toContain('Bienvenue CoachTest');
    expect(component.loading()).toBe(false);

    httpMock.verify();
  });
  it('should display an error when username already exists', () => {
    component.registerForm.patchValue({
      username: 'CoachTest',
      email: 'autre@example.com',
      password: 'TestCoach2026!',
      confirmPassword: 'TestCoach2026!',
    });

    component.onSubmit();

    // 1. Simuler l'initialisation CSRF
    const csrfRequest = httpMock.expectOne('/api/auth/csrf');

    csrfRequest.flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    // 2. Intercepter la demande d'inscription
    const registerRequest = httpMock.expectOne('/api/auth/register');

    expect(registerRequest.request.method).toBe('POST');

    // 3. Simuler un refus du backend
    registerRequest.flush(
      {
        error: 'Ce pseudo est déjà utilisé',
      },
      {
        status: 409,
        statusText: 'Conflict',
      }
    );

    // 4. Vérifier le comportement Angular
    expect(component.errorMessage()).toBe(
      'Ce pseudo est déjà utilisé'
    );

    expect(component.successMessage()).toBe('');

    expect(component.loading()).toBe(false);

    // Le formulaire doit conserver les informations
    expect(component.registerForm.controls.username.value)
      .toBe('CoachTest');

    httpMock.verify();
  });
});