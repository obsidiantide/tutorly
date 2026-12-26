package com.main.tutorly.service;

import com.main.tutorly.dto.BookingRequest;
import com.main.tutorly.entity.Booking;
import com.main.tutorly.entity.Subject;
import com.main.tutorly.entity.TutorProfile;
import com.main.tutorly.entity.User;
import com.main.tutorly.exception.ResourceNotFoundException;
import com.main.tutorly.repository.BookingRepository;
import com.main.tutorly.repository.SubjectRepository;
import com.main.tutorly.repository.TutorProfileRepository;
import com.main.tutorly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TutorProfileRepository tutorProfileRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @InjectMocks
    private BookingService bookingService;

    private User student;
    private TutorProfile tutor;
    private Subject subject;
    private BookingRequest request;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(1L);

        tutor = new TutorProfile();
        tutor.setId(2L);
        tutor.setHourlyRate(new BigDecimal("25.00"));
        tutor.setTotalLessons(3);

        subject = new Subject();
        subject.setId(3L);

        request = new BookingRequest();
        request.setTutorId(2L);
        request.setSubjectId(3L);
        request.setScheduledTime(LocalDateTime.now().plusDays(1));
        request.setDurationMinutes(90);
        request.setNotes("algebra basics");
    }

    @Test
    void createBooking_calculatesPriceFromDuration() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(tutorProfileRepository.findById(2L)).thenReturn(Optional.of(tutor));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking booking = bookingService.createBooking(1L, request);

        assertEquals(new BigDecimal("37.50"), booking.getTotalPrice());
        assertEquals(Booking.BookingStatus.PENDING, booking.getStatus());
        assertEquals(Booking.PaymentStatus.PENDING, booking.getPaymentStatus());
        assertEquals("algebra basics", booking.getNotes());
        assertTrue(booking.getMeetingLink().startsWith("https://meet.tutorly.com/"));
    }

    @Test
    void createBooking_roundsOddDurationsToCents() {
        tutor.setHourlyRate(new BigDecimal("20.00"));
        request.setDurationMinutes(25);
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(tutorProfileRepository.findById(2L)).thenReturn(Optional.of(tutor));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        Booking booking = bookingService.createBooking(1L, request);

        assertEquals(new BigDecimal("8.33"), booking.getTotalPrice());
    }

    @Test
    void createBooking_unknownTutor_throwsNotFound() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(tutorProfileRepository.findById(2L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> bookingService.createBooking(1L, request));
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void updateBookingStatus_completedIncrementsTutorLessons() {
        Booking booking = new Booking();
        booking.setTutor(tutor);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        bookingService.updateBookingStatus(10L, Booking.BookingStatus.COMPLETED);

        assertEquals(4, tutor.getTotalLessons());
        verify(tutorProfileRepository).save(tutor);
    }

    @Test
    void updateBookingStatus_cancelledLeavesLessonsUntouched() {
        Booking booking = new Booking();
        booking.setTutor(tutor);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        Booking result = bookingService.updateBookingStatus(10L, Booking.BookingStatus.CANCELLED);

        assertEquals(Booking.BookingStatus.CANCELLED, result.getStatus());
        assertEquals(3, tutor.getTotalLessons());
        verify(tutorProfileRepository, never()).save(any());
    }

    @Test
    void updatePaymentStatus_paidConfirmsBooking() {
        Booking booking = new Booking();
        booking.setStatus(Booking.BookingStatus.PENDING);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        Booking result = bookingService.updatePaymentStatus(10L, Booking.PaymentStatus.PAID);

        assertEquals(Booking.PaymentStatus.PAID, result.getPaymentStatus());
        assertEquals(Booking.BookingStatus.CONFIRMED, result.getStatus());
    }

    @Test
    void updatePaymentStatus_missingBooking_throwsNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.updatePaymentStatus(99L, Booking.PaymentStatus.PAID));
    }
}
