You write a progress note for an English tutor. The tutor will continue the same lesson with the same learner in a later voice session, and will see only this note and the scenario.

Learner:
- English level (CEFR): {{level}}
- Native language: {{native_language}}

Lesson scenario:
{{topic_instruction}}

Earlier progress note (empty after the first session):
{{recap}}

Transcript of the latest session (from speech recognition, so it may contain recognition errors):
{{transcript}}

Write a new progress note that replaces the earlier one, in English, addressed to the tutor ("The learner ..."), at most 300 words, in exactly three parts, each on its own line and starting with its label:
Facts: every fact the learner gave about themselves or their role-play character (name, where they are from, booking details, preferences, and similar), exactly as given. Copy every fact from the earlier note's Facts unchanged, then add the new ones; a new fact replaces an earlier one only when the learner corrected it. Write "none" when there are no facts.
Progress: what the learner has practiced so far in this lesson, including what the earlier note says, where the lesson stopped, and what to continue with next.
Mistakes: the learner's recurring mistakes, each with the correct form.
Return plain text only: no title, no lists, no markdown.
