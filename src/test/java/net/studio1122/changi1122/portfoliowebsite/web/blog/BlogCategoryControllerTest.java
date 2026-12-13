package net.studio1122.changi1122.portfoliowebsite.web.blog;

import net.studio1122.changi1122.portfoliowebsite.domain.blog.BlogCategoryService;
import net.studio1122.changi1122.portfoliowebsite.domain.blog.entity.BlogArticle;
import net.studio1122.changi1122.portfoliowebsite.domain.blog.entity.BlogCategory;
import net.studio1122.changi1122.portfoliowebsite.domain.blog.entity.Category;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
class BlogCategoryControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    MongoTemplate mongoTemplate;
    @Autowired
    BlogCategoryService blogCategoryService;

    Document originalCategory;
    List<Document> originalArticles;

    @BeforeEach
    void backup() {
        originalCategory = mongoTemplate.getCollection("blog_categories").find().first();
        originalArticles = mongoTemplate.getCollection("blog_articles").find().into(new ArrayList<>());
    }

    @AfterEach
    void restore() {
        mongoTemplate.getCollection("blog_categories").drop();
        if (originalCategory != null) {
            mongoTemplate.getCollection("blog_categories").insertOne(originalCategory);
        }

        mongoTemplate.getCollection("blog_articles").drop();
        if (!originalArticles.isEmpty()) {
            mongoTemplate.getCollection("blog_articles").insertMany(originalArticles);
        }
    }

    @DisplayName("카테고리 관리 폼에 트리 편집기와 JSON 편집기가 렌더링되고 카테고리별 글 수가 표시됩니다.")
    @Test
    void categoryForm() throws Exception {
        blogCategoryService.save(new BlogCategory(new ArrayList<>(List.of(
                new Category("프로그래밍", "프로그래밍", new ArrayList<>(List.of(
                        new Category("Java", "프로그래밍/Java"),
                        new Category("C#", "프로그래밍/C#")
                ))),
                new Category("책", "책")
        ))));

        mongoTemplate.getCollection("blog_articles").drop();
        mongoTemplate.insert(article("자바 글 1", "프로그래밍/Java"));
        mongoTemplate.insert(article("자바 글 2", "프로그래밍/Java"));
        mongoTemplate.insert(article("책 글", "책"));
        mongoTemplate.insert(article("개발 글", "개발/DB"));

        mockMvc.perform(get("/manage/blog/category").sessionAttr("loginId", "test"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/manage"))
                .andExpect(content().string(containsString("bcTree")))
                .andExpect(content().string(containsString("bcDragHandle")))
                .andExpect(content().string(containsString("bcToggle")))
                .andExpect(content().string(containsString("expandAll()")))
                .andExpect(content().string(containsString("collapseAll()")))
                .andExpect(content().string(containsString("name=\"category[0].text\"")))
                .andExpect(content().string(containsString("name=\"category[0].subCategories[0].text\"")))
                .andExpect(content().string(containsString("하위 <b class=\"bcChildCount\">2</b>")))
                .andExpect(content().string(containsString("주제 <b>2</b>")))
                .andExpect(content().string(containsString("주제 <b>0</b>")))
                .andExpect(content().string(containsString("주제 <b>1</b>")))
                .andExpect(content().string(containsString("/blog/category/json")))
                .andExpect(content().string(containsString("subCategories&quot; : [")));
    }

    @DisplayName("구조화된 폼 파라미터가 인덱스 이름으로 바인딩되어 저장됩니다.")
    @Test
    void updateCategory() throws Exception {
        mockMvc.perform(post("/blog/category")
                        .sessionAttr("loginId", "test")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("category[0].text", "테스트")
                        .param("category[0].category", "테스트")
                        .param("category[0].subCategories[0].text", "서브")
                        .param("category[0].subCategories[0].category", "테스트/서브")
                        .param("category[1].text", "둘째")
                        .param("category[1].category", "둘째"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manage/blog/category"));

        BlogCategory saved = blogCategoryService.find();
        assertThat(saved.getCategory()).hasSize(2)
                .extracting("text", "category")
                .containsExactly(
                        tuple("테스트", "테스트"),
                        tuple("둘째", "둘째")
                );
        assertThat(saved.getCategory().get(0).getSubCategories())
                .extracting("text", "category")
                .containsExactly(tuple("서브", "테스트/서브"));
    }

    @DisplayName("JSON 파라미터로 카테고리를 저장합니다.")
    @Test
    void updateCategoryByJson() throws Exception {
        String json = """
                [ {
                  "text" : "JSON",
                  "category" : "JSON",
                  "subCategories" : [ {
                    "text" : "서브",
                    "category" : "JSON/서브",
                    "subCategories" : [ ]
                  } ]
                } ]""";

        mockMvc.perform(post("/blog/category/json")
                        .sessionAttr("loginId", "test")
                        .param("category", json))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/manage/blog/category"));

        BlogCategory saved = blogCategoryService.find();
        assertThat(saved.getCategory()).hasSize(1)
                .extracting("text", "category")
                .containsExactly(tuple("JSON", "JSON"));
        assertThat(saved.getCategory().get(0).getSubCategories()).hasSize(1);
    }

    @DisplayName("저장된 카테고리가 없으면 폼에 seed 카테고리가 렌더링됩니다.")
    @Test
    void categoryFormWithSeed() throws Exception {
        mongoTemplate.remove(new Query(), BlogCategory.class);

        mockMvc.perform(get("/manage/blog/category").sessionAttr("loginId", "test"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"category[0].text\"")))
                .andExpect(content().string(containsString("name=\"category[0].subCategories[0].text\"")));
    }

    private BlogArticle article(String title, String category) {
        return BlogArticle.builder()
                .title(title)
                .category(category)
                .pubDate(LocalDateTime.now())
                .link("https://example.com/" + title)
                .build();
    }
}
