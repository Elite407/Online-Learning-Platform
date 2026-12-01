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

if __name__ == "__main__":
    port = int(os.environ.get("PORT", 8000))
    app.run(host="0.0.0.0", port=port)
