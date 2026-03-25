import { Routes, Route } from 'react-router-dom'
import AppShell from './components/layout/AppShell'
import DashboardPage from './pages/DashboardPage'
import ProjectsPage from './pages/ProjectsPage'
import SettingsPage from './pages/SettingsPage'
import ProjectCreatePage from './pages/ProjectCreatePage'
import SprintPlannerPage from './pages/SprintPlannerPage'
import AdrGeneratorPage from './pages/AdrGeneratorPage'
import DevPlannerPage from './pages/DevPlannerPage'
import GitHubConnectPage from './pages/GitHubConnectPage'
import DevAgentPage from './pages/DevAgentPage'
import ProjectHistoryPage from './pages/ProjectHistoryPage'
import RequirementsPage from './pages/RequirementsPage'
import DevToolsPage from './pages/DevToolsPage'

export default function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/projects" element={<ProjectsPage />} />
        <Route path="/settings" element={<SettingsPage />} />
        <Route path="/dev" element={<DevToolsPage />} />
        <Route path="/projects/new" element={<ProjectCreatePage />} />
        <Route path="/projects/:id/requirements" element={<RequirementsPage />} />
        <Route path="/projects/:id/sprint" element={<SprintPlannerPage />} />
        <Route path="/projects/:id/adr" element={<AdrGeneratorPage />} />
        <Route path="/projects/:id/planner" element={<DevPlannerPage />} />
        <Route path="/projects/:id/github" element={<GitHubConnectPage />} />
        <Route path="/projects/:id/dev" element={<DevAgentPage />} />
        <Route path="/projects/:id/history" element={<ProjectHistoryPage />} />
      </Route>
    </Routes>
  )
}
