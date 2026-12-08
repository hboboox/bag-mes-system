package com.example.mes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;

/**
 * 箱包智能制造排产系统 - Spring Boot 启动类
 * <p>
 * 实验三排产底座合并在 {@code com.example.mes.scheduling} 子包中，与原工程存在同名类
 * （WorkOrderController、GlobalExceptionHandler、BusinessException），
 * 因此使用全限定类名作为 Bean 名称，避免 Bean 名冲突且无需改动实验代码的类名。
 */
@SpringBootApplication(nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
public class MesApplication {

	public static void main(String[] args) {
		SpringApplication.run(MesApplication.class, args);
	}

}
