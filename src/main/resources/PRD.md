# Project: Professional News Aggregator Desktop Application
## Role and Objective

Act as a Senior Java Developer, JavaFX Architect, UI/UX Designer, API Integration Engineer, Database Engineer, and QA Engineer.

Build a professional, modern News Aggregator desktop application using:

- Java 21 LTS
- JavaFX 21
- FXML
- CSS
- Maven
- Java HttpClient
- SQLite
- Jackson for JSON processing
- JUnit 5 for testing

This is a pure Java desktop application. Do NOT use Spring Boot, React, Angular, web-based UI frameworks, or backend frameworks.

The application must have a polished, production-quality user experience, clean architecture, reusable components, and working functionality.

---

# 1. FIRST: Inspect the Environment and Installed Skills

Before implementation:

1. Inspect the current repository and existing project files.
2. Detect the installed JDK, Maven version, JavaFX compatibility, and IDE configuration.
3. Inspect all skills available to your agent environment.
4. Read and apply relevant installed skills, especially those related to:
    - UI/UX design
    - Java and JavaFX
    - FXML and CSS
    - Software architecture
    - Design patterns
    - API integration
    - Database design
    - Testing and code quality
5. If a relevant skill exists, actually read its instructions and follow them. Do not merely mention that you used it.
6. Do not invent skills or claim to have used unavailable skills.
7. If no suitable UI/UX skill is installed, use established desktop design principles and document this limitation.

Before coding, produce a short technical assessment and implementation plan.

Do not overwrite existing project work without inspecting it first.

# 2. Product Vision

Build a modern desktop News Aggregator that collects news from multiple sources and organizes it into a beautiful, easy-to-use interface.

The application should support:

- Browse latest news.
- Browse news by category.
- Search news by keyword.
- Filter by country and language where supported by the provider.
- View article details.
- Open original articles in the system browser.
- Bookmark articles.
- Manage preferred categories.
- Manage preferred sources.
- Switch between light and dark themes.
- Display loading, empty, and error states.
- Refresh news.
- Persist user preferences and bookmarks.

The interface should feel like a polished desktop news product, not a basic university CRUD application.

# 3. API Research and Selection

Research the official documentation of available news providers before choosing the final integration.

Evaluate:

- GNews API
- The Guardian Open Platform
- NewsAPI
- RSS feeds from reputable publishers

Compare them based on:

- Free-tier availability.
- Request limits.
- News freshness.
- Language and country coverage.
- Search capabilities.
- Category filtering.
- Article metadata.
- Image availability.
- Attribution requirements.
- Commercial and non-commercial licensing.
- API key requirements.
- Reliability and error handling.

Recommended starting point:

Use GNews as the primary API candidate for a multi-source academic prototype, subject to its current plan restrictions and terms.

Its free tier has usage and freshness limitations. Do not misrepresent delayed articles as real-time news.

Consider The Guardian API or RSS as optional additional providers.

IMPORTANT:

- Do not assume that any free plan permits commercial or public production use.
- Verify official licensing and usage restrictions.
- Do not scrape websites or bypass provider restrictions.
- Do not download and redistribute copyrighted full articles or images without permission.
- Display attribution and link users to the original publisher.
- Do not expose API keys in source code, FXML, CSS, Git history, or logs.
- Load secrets from environment variables or a local configuration file excluded from Git.
- Provide a clear setup guide for API credentials.
- Implement a mock-data provider so the application can be demonstrated without an API key.

# 4. API Architecture

Use a provider-independent architecture.

Create a NewsProvider interface.

Suggested methods:

- getTopHeadlines(...)
- searchNews(...)
- getNewsByCategory(...)

Implement:

- GNewsProvider
- GuardianNewsProvider (optional)
- MockNewsProvider

Create:

- NewsApiClient
- NewsProviderFactory
- NewsService
- NewsMapper

Use Java HttpClient for HTTP communication.

Requirements:

- Proper request timeouts.
- URL encoding.
- JSON parsing using Jackson.
- HTTP status validation.
- Meaningful exceptions.
- Rate-limit handling.
- Retry only when appropriate, using bounded retries and backoff.
- Avoid unnecessary API calls.
- Cache suitable responses.
- Support pagination if available.
- Normalize provider responses into one common NewsArticle model.
- Deduplicate articles using canonical URLs where possible.

Do not couple JavaFX controllers directly to API implementations.

# 5. Architecture and Design Patterns

Use a clean layered architecture:

Presentation:
- JavaFX
- FXML
- CSS
- Controllers
- Reusable UI components

Application:
- Services
- Application orchestration

Domain:
- Models
- Interfaces
- Business rules

Infrastructure:
- API providers
- HTTP clients
- SQLite repositories
- JSON mapping

Required Design Patterns:

Singleton:
1. NewsDataFetcher
2. UserSettingsManager

Factory:
1. NewsCategoryFactory
2. NewsContentFactory

Ensure these patterns have meaningful responsibilities and are actually used by the application.

Avoid unnecessary Singleton usage and global mutable state.

Use constructor injection where practical.

# 6. Data Models

Create appropriate domain models.

At minimum:

- NewsArticle
- NewsCategory
- NewsSource
- UserPreferences
- Bookmark
- NewsContent

NewsArticle should contain fields such as:

- id
- title
- description
- imageUrl
- articleUrl
- sourceName
- author
- publishedAt
- category
- language
- contentType

Handle missing fields and missing images safely.

Do not assume every API article has every field.

# 7. Database

Use SQLite with JDBC.

Create a database schema for:

- user_preferences
- preferred_categories
- preferred_sources
- bookmarks

Requirements:

- Foreign keys.
- Prepared statements.
- Database initialization.
- Repository interfaces and implementations.
- Proper resource management.
- Safe database transactions.
- Schema initialization or migrations.
- No SQL queries inside JavaFX controllers.

Do not store API credentials in the database.

# 8. UI/UX DESIGN — HIGH PRIORITY

Design a polished, modern desktop application.

Do not create a generic JavaFX tutorial interface.

Use FXML for structure and CSS for styling.

Before implementation, define:

- Design system.
- Color palette.
- Typography.
- Spacing scale.
- Component styles.
- Navigation structure.
- Responsive/adaptive layout behavior.
- Interaction states.

Visual direction:

- Modern editorial/news dashboard.
- Clean typography.
- Clear visual hierarchy.
- Professional card layouts.
- Consistent spacing.
- Carefully selected colors.
- Subtle borders and shadows.
- Consistent iconography.
- Elegant hover and focus states.
- Smooth but restrained transitions.
- Light and dark themes.

Suggested layout:

SIDEBAR:
- Logo and application name.
- Home.
- Discover.
- Bookmarks.
- Categories.
- Settings.

TOP BAR:
- Search field.
- Refresh action.
- Theme toggle.
- User/profile area if authentication is implemented.

MAIN CONTENT:
- Featured news section.
- Latest news.
- Category filters.
- News cards in a responsive grid.
- Loading placeholders.
- Empty states.
- Error states.

NEWS CARD:
- Article image.
- Category label.
- Source name.
- Published date.
- Article title.
- Short description.
- Bookmark action.
- Open article action.

ARTICLE DETAILS:
- Large article image when available.
- Title.
- Source and publication information.
- Description.
- Attribution.
- Open original article button.

SETTINGS:
- Preferred categories.
- Preferred sources.
- Theme selection.
- Language preferences.

UX REQUIREMENTS:

- Consistent visual language across all screens.
- No cluttered layouts.
- No excessive gradients or unnecessary animations.
- Do not use emoji as a substitute for a professional icon system.
- Use reusable FXML components for repeated UI elements.
- Make interactive elements keyboard accessible.
- Add visible focus states.
- Use tooltips where useful.
- Provide meaningful feedback for user actions.
- Avoid blocking the JavaFX Application Thread.
- Support window resizing and reasonable minimum dimensions.

Create reusable components such as:

- NewsCard
- FeaturedNewsCard
- CategoryChip
- SidebarNavigation
- SearchBar
- LoadingIndicator
- EmptyState
- ErrorState

# 9. JavaFX Technical Requirements

Use:

- Application
- Stage
- Scene
- FXMLLoader
- FXML
- Controllers
- CSS
- ObservableList
- PropertyValueFactory where appropriate
- Task and Service for background operations

Use JavaFX background tasks for API calls and database operations that may take time.

Never block the JavaFX Application Thread.

Use Platform.runLater only when necessary to update JavaFX UI from background threads.

Ensure that controllers release resources and background tasks are handled correctly.

# 10. Project Structure

Use a maintainable Maven project structure similar to:

src/main/java/com/newsaggregator/
Main.java

    config/
    controller/
    model/
    domain/
    service/
    repository/
    repository/impl/
    api/
    api/provider/
    factory/
    singleton/
    database/
    mapper/
    util/

src/main/resources/
fxml/
css/
images/
icons/
config/

src/test/java/com/newsaggregator/
service/
factory/
repository/
api/
util/

Adjust the structure when necessary, but maintain clear separation of responsibilities.

# 11. Maven Setup

Configure:

- Java 21.
- JavaFX 21.
- JavaFX Maven plugin.
- Jackson.
- SQLite JDBC.
- JUnit 5.
- Logging library if needed.

Use explicit, compatible dependency versions.

Configure the Maven JavaFX plugin so the project can run using:

mvn clean javafx:run

Document the required JDK and Maven versions.

# 12. Testing and Quality

Write meaningful tests for:

- Singleton instance behavior.
- Factory object creation.
- News mapping.
- Search and filtering.
- API response handling.
- API error handling.
- Repository operations.
- Bookmark persistence.
- User settings persistence.

Use mocked HTTP responses for API tests.

Do not depend on a live external API for ordinary unit tests.

Run:

mvn clean test

Then run the application and verify the main workflows.

Do not claim tests passed unless they were actually executed.

Do not commit or push changes unless explicitly authorized.

# 13. Development Workflow — IMPORTANT

Work incrementally, not as one giant implementation.

PHASE 1:
- Inspect environment and skills.
- Research APIs.
- Create Maven project.
- Configure JavaFX.
- Create initial package structure.
- Build a basic working JavaFX window.

PHASE 2:
- Implement domain models.
- Implement Singleton patterns.
- Implement Factory patterns.
- Write unit tests.

PHASE 3:
- Implement API abstraction.
- Implement GNews provider.
- Implement mock provider.
- Implement mapping and error handling.
- Test API integration.

PHASE 4:
- Build the design system.
- Implement the main dashboard.
- Implement reusable FXML components.
- Implement CSS themes.

PHASE 5:
- Connect controllers to services.
- Display real news data.
- Implement search and category filters.
- Implement article details.

PHASE 6:
- Implement SQLite.
- Implement bookmarks and preferences.
- Persist theme and settings.

PHASE 7:
- Polish UI/UX.
- Test all workflows.
- Fix bugs.
- Write documentation.

After each phase:

1. Summarize what was implemented.
2. List created and modified files.
3. Run relevant tests.
4. Report actual test results.
5. Identify known limitations.
6. Wait for review before moving to the next phase if the work is substantial.

# 14. Documentation

Create:

- README.md
- docs/ARCHITECTURE.md
- docs/API_SETUP.md
- docs/DATABASE.md
- docs/UI_DESIGN.md
- docs/TESTING.md

Document how to configure API keys, run the application, and use mock mode.

# 15. Final Acceptance Criteria

The project is not complete merely because it compiles.

It must:

- Launch successfully.
- Have a polished JavaFX interface.
- Use FXML and CSS correctly.
- Retrieve and display normalized news data.
- Work in mock mode without credentials.
- Support search and category filtering.
- Support bookmarks.
- Persist preferences.
- Implement all four required design-pattern classes.
- Handle API and database errors gracefully.
- Keep network and database operations off the JavaFX Application Thread.
- Pass the implemented automated tests.
- Have clear documentation.

Start with PHASE 1 only.

Do not implement the entire application immediately. First inspect the environment, available skills, and API options, then create the Maven setup and a working JavaFX starter window.

Provide the exact commands needed to run the project.