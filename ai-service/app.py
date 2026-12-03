"""
Flask Microservice for Socrates-OS AI Lecture Notes & Transcript Synthesis Engine.
Provides high-performance REST endpoints for Spring Boot backend integration.
"""

import os
from dotenv import load_dotenv        
load_dotenv()  

from flask import Flask, request, jsonify
from context_pyramid import ContextPyramid
from synthesizer import LectureSynthesizer
from rag_service import extract_text_from_pdf, answer_with_rag
from embeddings_rag import semantic_search_chunks
from transcript_loader import fetch_youtube_transcript, group_transcript_chunks
from adaptive_ai import (
    auto_tag_question,
    explain_adaptive_mistake,
    generate_adaptive_question,
    compute_tag_cooccurrence,
)
from instructor_ai import (
    suggest_quiz_questions,
    summarize_performance_trends,
)

app = Flask(__name__)
synthesizer = LectureSynthesizer()


@app.route("/health", methods=["GET"])
def health_check():
    return jsonify({
        "status": "UP",
        "service": "socrates-os-ai-synthesizer",
        "engine": "python-flask",
        "version": "1.0.0"
    }), 200


@app.route("/synthesize", methods=["POST"])
def run_synthesis():
    data = request.get_json(force=True, silent=True)
    if not data:
        return jsonify({"error": "Missing JSON request body"}), 400

    try:
        pyramid = ContextPyramid(**data)
        result = synthesizer.synthesize(pyramid)
        return jsonify(result.model_dump()), 200
    except Exception as e:
        return jsonify({"error": f"Synthesis failed: {str(e)}"}), 500


@app.route("/assistant", methods=["POST"])
def run_assistant():
    data = request.get_json(force=True, silent=True)
    if not data:
        return jsonify({"error": "Missing JSON request body"}), 400

    prompt = data.get("prompt", "")
    course_title = data.get("courseTitle", "")
    context_title = data.get("contextTitle", "")
    context_snippet = data.get("contextSnippet", "")

    reply = synthesizer.generate_assistant_reply(prompt, course_title, context_title, context_snippet)
    follow_ups = synthesizer.generate_follow_ups(prompt, context_title, context_snippet)
    return jsonify({
        "response": reply,
        "followUps": follow_ups
    }), 200

@app.route("/assistant/ask-with-pdf", methods=["POST"])
def ask_with_pdf():
    json_body = request.get_json(silent=True) or {}
    question = (request.form.get("question") or json_body.get("question") or "").strip()

    if not question:
        return jsonify({"error": "Missing required field: question"}), 400

    pdf_text = ""
    uploaded_file = request.files.get("file")
    if uploaded_file and uploaded_file.filename:
        try:
            pdf_text = extract_text_from_pdf(uploaded_file.read())
        except ValueError as e:
            return jsonify({"error": str(e)}), 400

    video_id = request.form.get("videoId") or json_body.get("videoId")
    lecture_title = request.form.get("lectureTitle") or json_body.get("lectureTitle") or "Course Lecture"
    course_title = request.form.get("courseTitle") or json_body.get("courseTitle") or "Course Content"
    transcript_text = request.form.get("transcriptText") or json_body.get("transcriptText")

    result = answer_with_rag(
        question=question,
        pdf_text=pdf_text,
        video_id=video_id,
        lecture_title=lecture_title,
        transcript_text=transcript_text,
        course_title=course_title,
    )
    return jsonify(result), 200


@app.route("/search/semantic", methods=["POST"])
def semantic_lecture_search():
    data = request.get_json(force=True, silent=True) or {}
    query = (data.get("query") or "").strip()
    if not query:
        return jsonify({"error": "Missing required field: query"}), 400

    chunks = data.get("chunks") or []
    video_id = data.get("videoId")
    lecture_title = data.get("lectureTitle") or "Course Lecture"
    if not chunks and video_id:
        chunks = group_transcript_chunks(fetch_youtube_transcript(video_id, lecture_title), window_size=8)

    top_k = int(data.get("topK") or 5)
    results = semantic_search_chunks(query, chunks, top_k=top_k)
    return jsonify({"query": query, "results": results}), 200


@app.route("/adaptive/auto-tag", methods=["POST"])
def adaptive_auto_tag():
    data = request.get_json(force=True, silent=True) or {}
    question_text = (data.get("questionText") or "").strip()
    available = data.get("availableSubtopics") or []
    if not question_text:
        return jsonify({"error": "Missing required field: questionText"}), 400
    suggestions = auto_tag_question(question_text, available)
    return jsonify({"suggestions": suggestions}), 200


@app.route("/adaptive/explain-mistake", methods=["POST"])
def adaptive_explain_mistake():
    data = request.get_json(force=True, silent=True) or {}
    question_text = (data.get("questionText") or "").strip()
    if not question_text:
        return jsonify({"error": "Missing required field: questionText"}), 400
    res = explain_adaptive_mistake(
        question_text=question_text,
        submitted_answer=data.get("submittedAnswer") or "",
        correct_answer=data.get("correctAnswer") or "",
        video_id=data.get("videoId"),
        lecture_title=data.get("lectureTitle") or "Course Lecture",
        transcript_text=data.get("transcriptText"),
    )
    return jsonify(res), 200


@app.route("/adaptive/generate-question", methods=["POST"])
def adaptive_generate_question():
    data = request.get_json(force=True, silent=True) or {}
    target_subtopics = data.get("targetSubtopics") or []
    course_title = data.get("courseTitle") or "Course"
    difficulty = data.get("difficulty") or "MEDIUM"
    generated = generate_adaptive_question(target_subtopics, course_title, difficulty)
    return jsonify(generated), 200


@app.route("/adaptive/cooccurrence", methods=["POST"])
def adaptive_cooccurrence():
    data = request.get_json(force=True, silent=True) or {}
    tag_sets = data.get("tagSets") or []
    pairs = compute_tag_cooccurrence(tag_sets)
    return jsonify({"pairs": pairs}), 200


@app.route("/instructor/suggest-questions", methods=["POST"])
def instructor_suggest_questions():
    data = request.get_json(force=True, silent=True) or {}
    lesson_title = (data.get("lessonTitle") or data.get("lesson_title") or "Course Lesson").strip()
    transcript_text = data.get("transcriptText") or data.get("transcript_text")
    video_id = data.get("videoId") or data.get("video_id")
    count = data.get("count", 5)
    question_types = data.get("questionTypes") or data.get("question_types") or ["MULTIPLE_CHOICE"]
    difficulty = data.get("difficulty") or "MEDIUM"

    try:
        result = suggest_quiz_questions(
            transcript_text=transcript_text,
            video_id=video_id,
            lesson_title=lesson_title,
            count=count,
            question_types=question_types,
            difficulty=difficulty,
        )
        return jsonify(result), 200
    except ValueError as e:
        return jsonify({"error": str(e)}), 400
    except Exception as e:
        return jsonify({"error": f"Question suggestion failed: {str(e)}"}), 500


@app.route("/instructor/performance-summary", methods=["POST"])
def instructor_performance_summary():
    data = request.get_json(force=True, silent=True) or {}
    course_title = (data.get("courseTitle") or data.get("course_title") or "Course").strip()
    aggregated_metrics = data.get("aggregatedMetrics") or data.get("aggregated_metrics")
    if not isinstance(aggregated_metrics, dict):
        return jsonify({"error": "Missing required object: aggregatedMetrics"}), 400

    try:
        result = summarize_performance_trends(
            course_title=course_title,
            aggregated_metrics=aggregated_metrics,
        )
        return jsonify(result), 200
    except ValueError as e:
        return jsonify({"error": str(e)}), 400
    except Exception as e:
        return jsonify({"error": f"Performance summary failed: {str(e)}"}), 500

if __name__ == "__main__":
    port = int(os.environ.get("PORT", 8000))
    app.run(host="0.0.0.0", port=port)
