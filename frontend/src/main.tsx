import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { AdminHome, RequireAdmin } from './pages/Admin'
import { AdminGame } from './pages/AdminGame'
import { AdminQuiz } from './pages/AdminQuiz'
import { Home } from './pages/Home'
import { Play } from './pages/Play'
import { Screen } from './pages/Screen'
import './styles.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/p/:code" element={<Play />} />
        <Route path="/screen/:code" element={<Screen />} />
        <Route path="/admin" element={<RequireAdmin><AdminHome /></RequireAdmin>} />
        <Route path="/admin/quizzes/:id" element={<RequireAdmin><AdminQuiz /></RequireAdmin>} />
        <Route path="/admin/games/:id" element={<RequireAdmin><AdminGame /></RequireAdmin>} />
        <Route path="*" element={<Home />} />
      </Routes>
    </BrowserRouter>
  </StrictMode>,
)
