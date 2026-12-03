// DEV-ONLY entry: installs sample API responses, then boots the normal app.
// Open /student-preview.html while `npm run dev` is running. `npm run build`
// only builds index.html, so neither this file nor the mocks ship to production.
import { installStudentPreview } from './studentPreviewMocks';

installStudentPreview();
import('../main.jsx');
