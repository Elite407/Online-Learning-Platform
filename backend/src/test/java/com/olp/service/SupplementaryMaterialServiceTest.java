package com.olp.service;

import com.olp.dto.ContentRemovalResponse;
import com.olp.dto.SupplementaryMaterialResponse;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplementaryMaterialServiceTest {

    @Mock
    private LectureMaterialRepository materialRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private CourseModuleRepository moduleRepository;
    @Mock
    private LectureRepository lectureRepository;
    @Mock
    private CourseInstructorRepository courseInstructorRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private MaterialStorageService materialStorageService;
    @Mock
    private VirusScanner virusScanner;
    @Mock
    private ContentDeclarationService contentDeclarationService;
    @Mock
    private LectureProgressRepository lectureProgressRepository;
    @Mock
    private LessonProgressRepository lessonProgressRepository;
    @Mock
    private CourseCompletionCriteriaRepository courseCompletionCriteriaRepository;

    @InjectMocks
    private SupplementaryMaterialService materialService;

    private User instructor;
    private User coInstructor;
    private User otherInstructor;
    private User admin;
    private User student;
    private Course course;
    private CourseModule module;
    private CourseSection section;
    private Lesson lesson;

    @BeforeEach
    void setUp() {
        instructor = new User("Dr. Chen", "chen@olp.com", "hash", "instructor");
        instructor.setId(10);

        coInstructor = new User("Dr. Co", "co@olp.com", "hash", "instructor");
        coInstructor.setId(11);

        otherInstructor = new User("Dr. Stranger", "stranger@olp.com", "hash", "instructor");
        otherInstructor.setId(12);

        admin = new User("Admin", "admin@olp.com", "hash", "admin");
        admin.setId(1);

        student = new User("Student", "student@olp.com", "hash", "student");
        student.setId(20);

        course = new Course();
        course.setId(100);
        course.setTitle("Distributed Systems");
        course.setInstructor(instructor);

        module = new CourseModule();
        module.setId(200);
        module.setCourse(course);

        section = new CourseSection();
        section.setId(300);
        section.setModule(module);

        lesson = new Lesson();
        lesson.setId(400);
        lesson.setTitle("Raft Consensus Algorithm");
        lesson.setLessonType(LessonType.MATERIAL);
        lesson.setSection(section);
    }

    @Test
    void testUploadMaterial_Success_LessonAttachment_ViewOnlyDefault() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "file", "raft_paper.pdf", "application/pdf", new byte[1024]);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doNothing().when(contentDeclarationService).assertDeclared(400);
        doNothing().when(materialStorageService).validateMaterial(file);
        when(virusScanner.scan(any(InputStream.class), eq("raft_paper.pdf")))
                .thenReturn(VirusScanner.ScanResult.clean());
        when(materialStorageService.storeMaterial(file))
                .thenReturn("/uploads/materials/uuid_raft_paper.pdf");
        when(materialRepository.save(any(LectureMaterial.class)))
                .thenAnswer(i -> {
                    LectureMaterial m = i.getArgument(0);
                    m.setId(1);
                    return m;
                });

        SupplementaryMaterialResponse response = materialService.uploadMaterial(
                instructor, 400, null, null, "Raft Paper Reading", file);

        assertNotNull(response);
        assertEquals(1, response.getId());
        assertEquals(400, response.getLessonId());
        assertEquals("Raft Paper Reading", response.getTitle());
        assertEquals("raft_paper.pdf", response.getOriginalFilename());
        assertEquals("pdf", response.getFileType());
        assertEquals(1024L, response.getFileSizeBytes());
        // Acceptance criteria: Must be view-only (isDownloadable = false) by default
        assertFalse(response.getIsDownloadable());
        assertEquals("CLEAN", response.getScanStatus());
        verify(contentDeclarationService, times(1)).assertDeclared(400);
        verify(materialStorageService, times(1)).storeMaterial(file);
    }

    @Test
    void testUploadMaterial_Success_ModuleAttachment() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "file", "module_slides.pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", new byte[2048]);

        when(moduleRepository.findById(200)).thenReturn(Optional.of(module));
        doNothing().when(materialStorageService).validateMaterial(file);
        when(virusScanner.scan(any(InputStream.class), eq("module_slides.pptx")))
                .thenReturn(VirusScanner.ScanResult.clean());
        when(materialStorageService.storeMaterial(file))
                .thenReturn("/uploads/materials/uuid_module_slides.pptx");
        when(materialRepository.save(any(LectureMaterial.class)))
                .thenAnswer(i -> i.getArgument(0));

        SupplementaryMaterialResponse response = materialService.uploadMaterial(
                instructor, null, 200, null, null, file);

        assertNotNull(response);
        assertEquals(200, response.getModuleId());
        assertEquals("module_slides.pptx", response.getTitle());
        assertFalse(response.getIsDownloadable());
    }

    @Test
    void testUploadMaterial_Success_CoInstructor() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", new byte[100]);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 11)).thenReturn(true);
        doNothing().when(contentDeclarationService).assertDeclared(400);
        when(virusScanner.scan(any(InputStream.class), anyString()))
                .thenReturn(VirusScanner.ScanResult.clean());
        when(materialStorageService.storeMaterial(file))
                .thenReturn("/uploads/materials/uuid_notes.txt");
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(i -> i.getArgument(0));

        SupplementaryMaterialResponse response = materialService.uploadMaterial(
                coInstructor, 400, null, null, null, file);

        assertNotNull(response);
    }

    @Test
    void testUploadMaterial_Success_Admin() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "file", "admin_guide.pdf", "application/pdf", new byte[500]);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doNothing().when(contentDeclarationService).assertDeclared(400);
        when(virusScanner.scan(any(InputStream.class), anyString()))
                .thenReturn(VirusScanner.ScanResult.clean());
        when(materialStorageService.storeMaterial(file))
                .thenReturn("/uploads/materials/uuid_admin_guide.pdf");
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(i -> i.getArgument(0));

        SupplementaryMaterialResponse response = materialService.uploadMaterial(
                admin, 400, null, null, null, file);

        assertNotNull(response);
    }

    @Test
    void testUploadMaterial_Fails_Unauthenticated() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        assertThrows(AccessDeniedException.class,
                () -> materialService.uploadMaterial(null, 400, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_Student() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        assertThrows(AccessDeniedException.class,
                () -> materialService.uploadMaterial(student, 400, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_UnauthorizedInstructor() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 12)).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> materialService.uploadMaterial(otherInstructor, 400, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_NoTargetSpecified() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        assertThrows(IllegalArgumentException.class,
                () -> materialService.uploadMaterial(instructor, null, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_LessonNotFound() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        when(lessonRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> materialService.uploadMaterial(instructor, 999, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_DeclarationBlocked() {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", new byte[100]);
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doThrow(new IllegalStateException("Content upload blocked: No valid content ownership declaration found"))
                .when(contentDeclarationService).assertDeclared(400);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> materialService.uploadMaterial(instructor, 400, null, null, null, file));
        assertTrue(ex.getMessage().contains("Content upload blocked"));
    }

    @Test
    void testUploadMaterial_Fails_DisallowedFile() {
        MockMultipartFile file = new MockMultipartFile("file", "bad.exe", "application/x-msdownload", new byte[100]);
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doNothing().when(contentDeclarationService).assertDeclared(400);
        doThrow(new IllegalArgumentException("Disallowed file extension: .exe"))
                .when(materialStorageService).validateMaterial(file);

        assertThrows(IllegalArgumentException.class,
                () -> materialService.uploadMaterial(instructor, 400, null, null, null, file));
    }

    @Test
    void testUploadMaterial_Fails_VirusDetected() throws IOException {
        MockMultipartFile file = new MockMultipartFile("file", "eicar.txt", "text/plain", new byte[100]);
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doNothing().when(contentDeclarationService).assertDeclared(400);
        doNothing().when(materialStorageService).validateMaterial(file);
        when(virusScanner.scan(any(InputStream.class), eq("eicar.txt")))
                .thenReturn(VirusScanner.ScanResult.infected("EICAR-Test-Signature"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> materialService.uploadMaterial(instructor, 400, null, null, null, file));
        assertTrue(ex.getMessage().contains("Malicious content detected"));
        // Verify infected file is never stored
        verify(materialStorageService, never()).storeMaterial(any());
        verify(materialRepository, never()).save(any());
    }

    @Test
    void testGetMaterialsByLesson_Success() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Title", "f.pdf", "/p/f.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(5);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(materialRepository.findByLessonId(400)).thenReturn(List.of(mat));

        List<SupplementaryMaterialResponse> list = materialService.getMaterialsByLesson(instructor, 400);
        assertEquals(1, list.size());
        assertEquals(5, list.get(0).getId());
    }

    @Test
    void testGetMaterialsByModule_Success() {
        LectureMaterial mat = new LectureMaterial(null, 200, null, 10, "Title", "f.pdf", "/p/f.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(6);

        when(moduleRepository.findById(200)).thenReturn(Optional.of(module));
        when(materialRepository.findByModuleId(200)).thenReturn(List.of(mat));

        List<SupplementaryMaterialResponse> list = materialService.getMaterialsByModule(instructor, 200);
        assertEquals(1, list.size());
        assertEquals(6, list.get(0).getId());
    }

    @Test
    void testGetMaterialById_Success() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Title", "f.pdf", "/p/f.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(7);

        when(materialRepository.findById(7)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));

        SupplementaryMaterialResponse resp = materialService.getMaterialById(instructor, 7);
        assertNotNull(resp);
        assertEquals(7, resp.getId());
    }

    @Test
    void testDeleteMaterial_Success() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Title", "f.pdf", "/p/f.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(8);

        when(materialRepository.findById(8)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        doNothing().when(materialStorageService).deleteMaterialFile("/p/f.pdf");
        doNothing().when(materialRepository).delete(mat);

        assertDoesNotThrow(() -> materialService.deleteMaterial(instructor, 8));
        verify(materialStorageService, times(1)).deleteMaterialFile("/p/f.pdf");
        verify(materialRepository, times(1)).delete(mat);
    }

    @Test
    void testDeleteMaterial_Fails_NotFound() {
        when(materialRepository.findById(99)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> materialService.deleteMaterial(instructor, 99));
    }

    @Test
    void testResolveUser_PrincipalIsUser() {
        Authentication auth = new UsernamePasswordAuthenticationToken(instructor, null);
        User resolved = materialService.resolveUser(auth);
        assertEquals(instructor, resolved);
    }

    @Test
    void testResolveUser_PrincipalIsString_FindsByEmail() {
        Authentication auth = new UsernamePasswordAuthenticationToken("chen@olp.com", null);
        when(userRepository.findByEmail("chen@olp.com")).thenReturn(Optional.of(instructor));

        User resolved = materialService.resolveUser(auth);
        assertEquals(instructor, resolved);
    }

    @Test
    void testUpdateDownloadableStatus_Success_InstructorOwner() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(15);

        when(materialRepository.findById(15)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplementaryMaterialResponse resp = materialService.updateDownloadableStatus(instructor, 15, true);

        assertNotNull(resp);
        assertTrue(resp.getIsDownloadable());
        verify(materialRepository, times(1)).save(mat);
    }

    @Test
    void testUpdateDownloadableStatus_Success_CoInstructor() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(16);

        when(materialRepository.findById(16)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 11)).thenReturn(true);
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplementaryMaterialResponse resp = materialService.updateDownloadableStatus(coInstructor, 16, true);

        assertNotNull(resp);
        assertTrue(resp.getIsDownloadable());
        verify(materialRepository, times(1)).save(mat);
    }

    @Test
    void testUpdateDownloadableStatus_Success_Admin() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, true);
        mat.setId(17);

        when(materialRepository.findById(17)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplementaryMaterialResponse resp = materialService.updateDownloadableStatus(admin, 17, false);

        assertNotNull(resp);
        assertFalse(resp.getIsDownloadable());
        verify(materialRepository, times(1)).save(mat);
    }

    @Test
    void testUpdateDownloadableStatus_Fails_UnrelatedInstructor() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(18);

        when(materialRepository.findById(18)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 12)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () ->
                materialService.updateDownloadableStatus(otherInstructor, 18, true));
        verify(materialRepository, never()).save(any());
    }

    @Test
    void testUpdateDownloadableStatus_Fails_Student() {
        assertThrows(AccessDeniedException.class, () ->
                materialService.updateDownloadableStatus(student, 19, true));
        verify(materialRepository, never()).save(any());
    }

    @Test
    void testUpdateDownloadableStatus_Fails_NotFound() {
        when(materialRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                materialService.updateDownloadableStatus(instructor, 999, true));
        verify(materialRepository, never()).save(any());
    }

    // =========================================================================
    // FR-I16 (Step 19) TESTS: REORDER, REPLACE, REMOVE
    // =========================================================================

    @Test
    void testReorderMaterialsInLesson_Success_ContiguousIndexing() {
        LectureMaterial m1 = new LectureMaterial(400, null, null, 10, "Item 1", "1.pdf", "/p/1.pdf", "pdf", "application/pdf", 100L, false);
        m1.setId(21);
        m1.setOrderIndex(1);

        LectureMaterial m2 = new LectureMaterial(400, null, null, 10, "Item 2", "2.pdf", "/p/2.pdf", "pdf", "application/pdf", 100L, false);
        m2.setId(22);
        m2.setOrderIndex(2);

        LectureMaterial m3 = new LectureMaterial(400, null, null, 10, "Item 3", "3.pdf", "/p/3.pdf", "pdf", "application/pdf", 100L, false);
        m3.setId(23);
        m3.setOrderIndex(3);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(materialRepository.findByLessonId(400)).thenReturn(List.of(m1, m2, m3));

        List<SupplementaryMaterialResponse> reordered = materialService.reorderMaterialsInLesson(
                instructor, 400, List.of(23, 21, 22));

        assertEquals(3, reordered.size());
        assertEquals(23, reordered.get(0).getId());
        assertEquals(1, reordered.get(0).getOrderIndex());
        assertEquals(21, reordered.get(1).getId());
        assertEquals(2, reordered.get(1).getOrderIndex());
        assertEquals(22, reordered.get(2).getId());
        assertEquals(3, reordered.get(2).getOrderIndex());

        verify(materialRepository, times(3)).save(any(LectureMaterial.class));
    }

    @Test
    void testReorderMaterialsInLesson_RejectsIdFromAnotherLesson() {
        LectureMaterial m1 = new LectureMaterial(400, null, null, 10, "Item 1", "1.pdf", "/p/1.pdf", "pdf", "application/pdf", 100L, false);
        m1.setId(21);

        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(materialRepository.findByLessonId(400)).thenReturn(List.of(m1));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                materialService.reorderMaterialsInLesson(instructor, 400, List.of(21, 999)));
        assertTrue(ex.getMessage().contains("does not belong to lesson ID 400"));
        verify(materialRepository, never()).save(any());
    }

    @Test
    void testReorderMaterialsInLesson_RejectsDuplicates() {
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                materialService.reorderMaterialsInLesson(instructor, 400, List.of(21, 21)));
        assertTrue(ex.getMessage().contains("Duplicate material ID"));
    }

    @Test
    void testReorderMaterialsInLesson_RejectsEmptyList() {
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                materialService.reorderMaterialsInLesson(instructor, 400, List.of()));
        assertTrue(ex.getMessage().contains("cannot be empty"));
    }

    @Test
    void testReplaceMaterialFile_Success_PreservesLessonAndProgressReferences() throws Exception {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Original Slides", "old.pdf", "/p/old.pdf", "pdf", "application/pdf", 500L, true);
        mat.setId(30);
        mat.setOrderIndex(5);

        MockMultipartFile newFile = new MockMultipartFile("file", "updated.pdf", "application/pdf", new byte[2048]);

        when(materialRepository.findById(30)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(virusScanner.scan(any(), eq("updated.pdf"))).thenReturn(VirusScanner.ScanResult.clean());
        doNothing().when(materialStorageService).deleteMaterialFile("/p/old.pdf");
        when(materialStorageService.storeMaterial(newFile)).thenReturn("/p/updated.pdf");
        when(materialRepository.save(any(LectureMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplementaryMaterialResponse resp = materialService.replaceMaterialFile(instructor, 30, newFile);

        assertNotNull(resp);
        assertEquals(30, resp.getId());
        assertEquals(400, resp.getLessonId());
        assertEquals(5, resp.getOrderIndex());
        assertTrue(resp.getIsDownloadable());
        assertEquals("updated.pdf", resp.getOriginalFilename());
        assertEquals("/p/updated.pdf", resp.getFileUrl());
        assertEquals(2048L, resp.getFileSizeBytes());

        verify(materialStorageService, times(1)).deleteMaterialFile("/p/old.pdf");
        verify(materialStorageService, times(1)).storeMaterial(newFile);
        verify(materialRepository, times(1)).save(mat);
    }

    @Test
    void testReplaceMaterialFile_Fails_VirusInfected() throws Exception {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Original Slides", "old.pdf", "/p/old.pdf", "pdf", "application/pdf", 500L, true);
        mat.setId(31);

        MockMultipartFile infectedFile = new MockMultipartFile("file", "virus.pdf", "application/pdf", new byte[1024]);

        when(materialRepository.findById(31)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(virusScanner.scan(any(), eq("virus.pdf"))).thenReturn(VirusScanner.ScanResult.infected("Trojan.Test"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                materialService.replaceMaterialFile(instructor, 31, infectedFile));
        assertTrue(ex.getMessage().contains("Malicious content detected"));

        verify(materialStorageService, never()).storeMaterial(any());
        verify(materialRepository, never()).save(any());
    }

    @Test
    void testRemoveMaterial_NoProgress_HardDeletesAndRemovesFile() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(40);

        when(materialRepository.findById(40)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.existsByLessonId(400)).thenReturn(false);
        when(lectureProgressRepository.existsByLectureId(400)).thenReturn(false);

        ContentRemovalResponse response = materialService.removeMaterial(instructor, 40);

        assertNotNull(response);
        assertEquals(40, response.getId());
        assertTrue(response.isDeleted());
        assertFalse(response.isSoftDeleted());
        assertFalse(response.isCriteriaWarning());
        assertNull(response.getWarning());

        verify(materialStorageService, times(1)).deleteMaterialFile("/p/s.pdf");
        verify(materialRepository, times(1)).delete(mat);
    }

    @Test
    void testRemoveMaterial_WithProgress_SoftDeletesAndPreservesFile() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(41);

        when(materialRepository.findById(41)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.existsByLessonId(400)).thenReturn(true);

        ContentRemovalResponse response = materialService.removeMaterial(instructor, 41);

        assertNotNull(response);
        assertEquals(41, response.getId());
        assertTrue(response.isDeleted());
        assertTrue(response.isSoftDeleted());
        assertNotNull(response.getWarning());
        assertTrue(response.getWarning().contains("active student progress"));

        verify(materialStorageService, never()).deleteMaterialFile(any());
        verify(materialRepository, never()).delete(any());
        verify(materialRepository, times(1)).save(mat);
        assertNotNull(mat.getDeletedAt());
    }

    @Test
    void testRemoveMaterial_WithCompletionCriteriaWarning() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(42);

        CourseCompletionCriteria criteria = new CourseCompletionCriteria(course);
        criteria.setMandatoryLessonIds("400,401");

        when(materialRepository.findById(42)).thenReturn(Optional.of(mat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.existsByLessonId(400)).thenReturn(false);
        when(lectureProgressRepository.existsByLectureId(400)).thenReturn(false);
        when(courseCompletionCriteriaRepository.findByCourseId(100)).thenReturn(Optional.of(criteria));

        ContentRemovalResponse response = materialService.removeMaterial(instructor, 42);

        assertNotNull(response);
        assertTrue(response.isDeleted());
        assertFalse(response.isSoftDeleted());
        assertTrue(response.isCriteriaWarning());
        assertNotNull(response.getWarning());
        assertTrue(response.getWarning().contains("course completion criteria"));
    }

    @Test
    void testRemoveMaterial_Fails_AlreadyDeleted() {
        LectureMaterial mat = new LectureMaterial(400, null, null, 10, "Slides", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        mat.setId(43);
        mat.setDeletedAt(java.time.LocalDateTime.now());

        when(materialRepository.findById(43)).thenReturn(Optional.of(mat));

        assertThrows(ResourceNotFoundException.class, () ->
                materialService.removeMaterial(instructor, 43));
        verify(materialRepository, never()).delete(any());
    }

    @Test
    void testResolveModuleAndLectureMaterialsAndProgressBranches_KillsMutants() throws IOException {
        // Module-attached material lookup + retrieval
        LectureMaterial modMat = new LectureMaterial(null, 200, null, 10, "Module Pack", "m.pdf", "/p/m.pdf", "pdf", "application/pdf", 250L, true);
        modMat.setId(61);
        modMat.setOrderIndex(1);
        LectureMaterial deletedModMat = new LectureMaterial(null, 200, null, 10, "Deleted", "d.pdf", "/p/d.pdf", "pdf", "application/pdf", 10L, false);
        deletedModMat.setId(62);
        deletedModMat.setDeletedAt(java.time.LocalDateTime.now());

        when(moduleRepository.findById(200)).thenReturn(Optional.of(module));
        when(materialRepository.findById(61)).thenReturn(Optional.of(modMat));
        assertEquals(61, materialService.getMaterialById(instructor, 61).getId());

        when(materialRepository.findByModuleId(200)).thenReturn(List.of(deletedModMat, modMat));
        List<SupplementaryMaterialResponse> modList = materialService.getMaterialsByModule(instructor, 200);
        assertEquals(1, modList.size());
        assertEquals("Module Pack", modList.get(0).getTitle());

        // Lecture-attached material lookup + lecture progress soft-delete
        Lecture lecture = new Lecture(course, "L1", "https://yt", "1", 1);
        lecture.setId(500);
        LectureMaterial lecMat = new LectureMaterial(null, null, 500, 10, "Lecture Notes", "l.pdf", "/p/l.pdf", "pdf", "application/pdf", 300L, false);
        lecMat.setId(63);
        when(lectureRepository.findById(500)).thenReturn(Optional.of(lecture));
        when(materialRepository.findById(63)).thenReturn(Optional.of(lecMat));
        when(lectureProgressRepository.existsByLectureId(500)).thenReturn(true);
        when(materialRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ContentRemovalResponse lecRemoval = materialService.removeMaterial(instructor, 63);
        assertTrue(lecRemoval.isSoftDeleted());
        assertNotNull(lecMat.getDeletedAt());

        // Orphan material throws ResourceNotFoundException
        LectureMaterial orphanMat = new LectureMaterial(null, null, null, 10, "Orphan", "o.pdf", "/p/o.pdf", "pdf", "application/pdf", 10L, false);
        orphanMat.setId(64);
        when(materialRepository.findById(64)).thenReturn(Optional.of(orphanMat));
        assertThrows(ResourceNotFoundException.class, () -> materialService.getMaterialById(instructor, 64));

        // Lesson material with lecture progress on lessonId + criteria lookup exception graceful fallback
        LectureMaterial lMat = new LectureMaterial(400, null, null, 10, "Sheet", "s.pdf", "/p/s.pdf", "pdf", "application/pdf", 100L, false);
        lMat.setId(65);
        when(materialRepository.findById(65)).thenReturn(Optional.of(lMat));
        when(lessonRepository.findById(400)).thenReturn(Optional.of(lesson));
        when(lessonProgressRepository.existsByLessonId(400)).thenReturn(false);
        when(lectureProgressRepository.existsByLectureId(400)).thenReturn(true);
        when(courseCompletionCriteriaRepository.findByCourseId(100)).thenThrow(new RuntimeException("db timeout"));

        ContentRemovalResponse lRemoval = materialService.removeMaterial(instructor, 65);
        assertTrue(lRemoval.isSoftDeleted());
        assertFalse(lRemoval.isCriteriaWarning());

        // replaceMaterialFile asserts updated fields & verifies delete+store+save
        LectureMaterial repMat = new LectureMaterial(400, null, null, 10, "Old", "old.pdf", "/p/old.pdf", "pdf", "application/pdf", 100L, false);
        repMat.setId(66);
        when(materialRepository.findById(66)).thenReturn(Optional.of(repMat));
        MockMultipartFile replacement = new MockMultipartFile("file", "new-slides.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "hello".getBytes());
        when(virusScanner.scan(any(InputStream.class), eq("new-slides.docx"))).thenReturn(VirusScanner.ScanResult.clean());
        when(materialStorageService.storeMaterial(replacement)).thenReturn("/p/new-slides.docx");

        SupplementaryMaterialResponse replaced = materialService.replaceMaterialFile(instructor, 66, replacement);
        assertEquals("/p/new-slides.docx", repMat.getFileUrl());
        assertEquals("new-slides.docx", replaced.getOriginalFilename());
        assertEquals("docx", replaced.getFileType());
        assertEquals(5L, replaced.getFileSizeBytes());
        assertNotNull(repMat.getUpdatedAt());
        verify(materialStorageService).deleteMaterialFile("/p/old.pdf");
    }
}

