package com.olp.service;

import com.olp.dto.SubtopicRequest;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubtopicServiceTest {

    @Mock private SubtopicRepository subtopicRepository;
    @Mock private QuestionSubtopicRepository questionSubtopicRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private StudentSubtopicMasteryRepository masteryRepository;

    @InjectMocks
    private SubtopicService subtopicService;

    @Test
    void testCreateSubtopic_GeneratesSlugAndSaves() {
        Course course = new Course();
        course.setId(5);
        when(courseRepository.findById(5)).thenReturn(Optional.of(course));
        when(subtopicRepository.save(any(Subtopic.class))).thenAnswer(inv -> inv.getArgument(0));

        SubtopicRequest req = new SubtopicRequest();
        req.setName("Dynamic Programming");

        Subtopic saved = subtopicService.createSubtopic(5, req);
        assertEquals("dynamic-programming", saved.getSlug());
        assertEquals("Dynamic Programming", saved.getName());
    }

    @Test
    void testBackfillFromLegacyTags_LinksUntaggedQuestions() {
        Course course = new Course();
        course.setId(5);
        Question q = new Question();
        q.setId(22);
        q.setTopic("Graphs");
        q.setTags("bfs, dfs");

        when(courseRepository.findById(5)).thenReturn(Optional.of(course));
        when(questionRepository.findByCourseIdOrderByCreatedAtDesc(5)).thenReturn(List.of(q));
        when(questionSubtopicRepository.findByQuestionIdWithSubtopic(22)).thenReturn(List.of());
        when(subtopicRepository.findByCourseIdAndSlug(eq(5), any())).thenReturn(Optional.empty());
        when(subtopicRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(questionSubtopicRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        int count = subtopicService.backfillFromLegacyTags(5);
        assertEquals(3, count);
    }
}
