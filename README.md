# RepoMind AI

**RepoMind AI** is an AI-powered repository intelligence platform that helps developers understand, analyze, and improve GitHub repositories through automated architecture insights, code reviews, and repository-aware conversational assistance.

The platform combines **Retrieval-Augmented Generation (RAG)**, **vector search**, and **Generative AI** to transform complex codebases into actionable insights, enabling faster project onboarding and code comprehension.

---

## Key Features

### Repository Analysis

* Analyze public GitHub repositories.
* Extract repository metadata and project structure.
* Generate high-level project summaries.

### Architecture Insights

* Identify application layers and system structure.
* Generate architecture explanations for unfamiliar codebases.
* Highlight major components and their responsibilities.

### AI-Powered Code Review

* Review source code for maintainability and readability.
* Generate improvement recommendations.
* Identify potential architectural and design concerns.

### Repository Knowledge Assistant

* Chat with repositories using a repository-aware AI assistant.
* Retrieve relevant code snippets using semantic search.
* Generate grounded responses using Retrieval-Augmented Generation (RAG).

### Interview Question Generator

* Create repository-specific interview questions.
* Generate beginner, intermediate, and advanced questions.
* Provide technical explanations based on repository context.

### Analysis History

* Store and manage repository analyses.
* Revisit previous reports and insights.

---

## Tech Stack

### Frontend

* React.js
* Tailwind CSS
* Axios

### Backend

* Java
* Spring Boot
* Spring Security
* JWT Authentication

### Database

* PostgreSQL

### AI & Retrieval

* Gemini API
* ChromaDB
* Retrieval-Augmented Generation (RAG)

### DevOps

* Docker
* Docker Compose

### External Integrations

* GitHub REST API

---

## How It Works

1. User submits a GitHub repository URL.
2. The platform fetches repository metadata and source files using the GitHub API.
3. Repository files are chunked and converted into vector embeddings.
4. Embeddings are stored in ChromaDB for semantic retrieval.
5. Relevant code chunks are retrieved when users request repository insights or ask questions.
6. Gemini AI generates contextual responses using retrieved repository information.
7. Results are presented through an interactive dashboard.

---

## Core Functionalities

* Repository Analysis
* Architecture Discovery
* AI Code Review
* Repository Chat Assistant
* Interview Question Generation
* Analysis History Management
* JWT-Based Authentication

---

## Future Enhancements

* Multi-repository comparison
* Repository dependency visualization
* Advanced security analysis
* Team collaboration features
* CI/CD pipeline integration
* Support for additional LLM providers

---

## Author

**Harshini Mamidipalli**

Computer Science Engineering Student
